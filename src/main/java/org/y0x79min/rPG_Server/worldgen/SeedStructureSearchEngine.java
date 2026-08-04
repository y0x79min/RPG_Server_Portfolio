package org.y0x79min.rPG_Server.worldgen;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.core.RegistryAccess;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.LevelHeightAccessor;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.biome.BiomeSource;
import net.minecraft.world.level.chunk.ChunkGenerator;
import net.minecraft.world.level.chunk.ChunkGeneratorStructureState;
import net.minecraft.world.level.levelgen.LegacyRandomSource;
import net.minecraft.world.level.levelgen.RandomState;
import net.minecraft.world.level.levelgen.WorldgenRandom;
import net.minecraft.world.level.levelgen.structure.Structure;
import net.minecraft.world.level.levelgen.structure.StructureSet;
import net.minecraft.world.level.levelgen.structure.pieces.StructurePiecesBuilder;
import net.minecraft.world.level.levelgen.structure.placement.ConcentricRingsStructurePlacement;
import net.minecraft.world.level.levelgen.structure.placement.RandomSpreadStructurePlacement;
import net.minecraft.world.level.levelgen.structure.placement.StructurePlacement;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructureTemplateManager;
import org.bukkit.World;
import org.bukkit.craftbukkit.CraftWorld;
import org.bukkit.craftbukkit.generator.structure.CraftStructure;
import org.y0x79min.rPG_Server.boss.BossRegionType;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.ThreadFactory;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicLong;

/**
 * Minecraft 26.1.2의 서버 내장 월드젠 엔진으로 구조물을 찾는다.
 *
 * <p>월드의 저장 청크나 구조물 시작 정보는 읽지 않는다. 현재 마이닝 월드에서
 * 시드와 불변 월드젠 컨텍스트만 캡처한 뒤, 구조물 배치와 생성 가능 여부를
 * 전용 작업 스레드에서 매번 새로 계산한다. 구조물 후보와 검색 결과는 캐시하지 않는다.</p>
 */
public final class SeedStructureSearchEngine implements AutoCloseable {

    private static final int GENERATION_POINT_MARGIN_BLOCKS = 128;

    private final ExecutorService executor;
    private final AtomicLong generation = new AtomicLong();

    public SeedStructureSearchEngine() {
        AtomicInteger threadNumber = new AtomicInteger();
        ThreadFactory factory = runnable -> {
            Thread thread = new Thread(runnable,
                    "RPGServer-seed-structure-" + threadNumber.incrementAndGet());
            thread.setDaemon(true);
            thread.setPriority(Thread.NORM_PRIORITY - 1);
            return thread;
        };
        int threads = Math.max(1, Math.min(2, Runtime.getRuntime().availableProcessors() / 2));
        this.executor = Executors.newFixedThreadPool(threads, factory);
    }

    /**
     * Bukkit 메인 스레드에서 요청을 준비하고 실제 계산은 전용 스레드에서 실행한다.
     */
    public CompletableFuture<SearchResult> findNearestAsync(
            World world,
            BossRegionType targetType,
            int originX,
            int originZ,
            int radiusBlocks,
            Set<Long> excludedChunks) {
        if (!(world instanceof CraftWorld craftWorld)) {
            return CompletableFuture.failedFuture(new IllegalArgumentException("Paper 월드가 아닙니다."));
        }
        if (targetType == null || radiusBlocks < 0) {
            return CompletableFuture.failedFuture(new IllegalArgumentException("잘못된 구조물 검색 요청입니다."));
        }

        SearchContext context = prepareContext(craftWorld.getHandle(), targetType);
        Set<Long> exclusions = excludedChunks == null || excludedChunks.isEmpty()
                ? Set.of()
                : Set.copyOf(excludedChunks);
        long requestGeneration = generation.get();
        return CompletableFuture.supplyAsync(
                () -> search(context, originX, originZ, radiusBlocks, exclusions, requestGeneration),
                executor);
    }

    /** 주간 마이닝 월드 전환 시 이전 회차의 진행 중 계산을 무효화한다. */
    public void invalidate() {
        generation.incrementAndGet();
    }

    private SearchContext prepareContext(ServerLevel level, BossRegionType targetType) {
        ChunkGenerator generator = level.getChunkSource().getGenerator();
        ChunkGeneratorStructureState structureState = level.getChunkSource().getGeneratorState();

        Map<Structure, org.bukkit.generator.structure.Structure> accepted = new IdentityHashMap<>();
        for (org.bukkit.generator.structure.Structure bukkitStructure : targetType.getStructures()) {
            Holder<Structure> holder = CraftStructure.bukkitToMinecraftHolder(bukkitStructure);
            accepted.put(holder.value(), bukkitStructure);
        }

        List<StructureSetPlan> plans = new ArrayList<>();
        for (Holder<StructureSet> setHolder : structureState.possibleStructureSets()) {
            StructureSet set = setHolder.value();
            boolean relevant = set.structures().stream()
                    .anyMatch(entry -> accepted.containsKey(entry.structure().value()));
            if (relevant) {
                plans.add(new StructureSetPlan(set, set.placement()));
            }
        }

        return new SearchContext(
                level.getSeed(),
                level.registryAccess(),
                generator,
                generator.getBiomeSource(),
                level.getChunkSource().randomState(),
                structureState,
                level.getStructureManager(),
                new FixedHeightAccessor(level.getMinY(), level.getHeight()),
                Map.copyOf(accepted),
                List.copyOf(plans));
    }

    private SearchResult search(
            SearchContext context,
            int originX,
            int originZ,
            int radiusBlocks,
            Set<Long> excludedChunks,
            long requestGeneration) {
        long started = System.nanoTime();
        double radiusSquared = (double) radiusBlocks * radiusBlocks;
        Candidate best = null;
        int checkedCandidates = 0;

        for (StructureSetPlan plan : context.plans()) {
            checkCancelled(requestGeneration);
            StructurePlacement placement = plan.placement();

            if (placement instanceof RandomSpreadStructurePlacement randomPlacement) {
                RandomSpreadResult result = searchRandomSpread(
                        context,
                        plan,
                        randomPlacement,
                        originX,
                        originZ,
                        radiusBlocks,
                        radiusSquared,
                        best,
                        excludedChunks,
                        requestGeneration);
                best = result.best();
                checkedCandidates += result.checkedCandidates();
            } else if (placement instanceof ConcentricRingsStructurePlacement ringsPlacement) {
                RandomSpreadResult result = searchRings(
                        context,
                        plan,
                        ringsPlacement,
                        originX,
                        originZ,
                        radiusSquared,
                        best,
                        excludedChunks,
                        requestGeneration);
                best = result.best();
                checkedCandidates += result.checkedCandidates();
            }
        }

        long elapsedMillis = (System.nanoTime() - started) / 1_000_000L;
        if (best == null) {
            return new SearchResult(null, checkedCandidates, elapsedMillis);
        }

        org.bukkit.generator.structure.Structure bukkitStructure = context.accepted().get(best.structure().value());
        FoundStructure found = new FoundStructure(
                best.position().getX(),
                best.position().getY(),
                best.position().getZ(),
                best.chunkPos().x(),
                best.chunkPos().z(),
                bukkitStructure,
                Math.sqrt(best.distanceSquared()));
        return new SearchResult(found, checkedCandidates, elapsedMillis);
    }

    private RandomSpreadResult searchRandomSpread(
            SearchContext context,
            StructureSetPlan plan,
            RandomSpreadStructurePlacement placement,
            int originX,
            int originZ,
            int radiusBlocks,
            double radiusSquared,
            Candidate currentBest,
            Set<Long> excludedChunks,
            long requestGeneration) {
        int spacing = placement.spacing();
        int searchExtent = radiusBlocks + GENERATION_POINT_MARGIN_BLOCKS;
        int minChunkX = Math.floorDiv(originX - searchExtent, 16);
        int maxChunkX = Math.floorDiv(originX + searchExtent, 16);
        int minChunkZ = Math.floorDiv(originZ - searchExtent, 16);
        int maxChunkZ = Math.floorDiv(originZ + searchExtent, 16);
        int minRegionX = Math.floorDiv(minChunkX, spacing);
        int maxRegionX = Math.floorDiv(maxChunkX, spacing);
        int minRegionZ = Math.floorDiv(minChunkZ, spacing);
        int maxRegionZ = Math.floorDiv(maxChunkZ, spacing);

        int originChunkX = Math.floorDiv(originX, 16);
        int originChunkZ = Math.floorDiv(originZ, 16);
        int originRegionX = Math.floorDiv(originChunkX, spacing);
        int originRegionZ = Math.floorDiv(originChunkZ, spacing);
        int maxRing = Math.max(
                Math.max(originRegionX - minRegionX, maxRegionX - originRegionX),
                Math.max(originRegionZ - minRegionZ, maxRegionZ - originRegionZ));

        ResourceKey<StructureSet> setKey = placement instanceof ChunkGeneratorStructureState.KeyedRandomSpreadStructurePlacement keyed
                ? keyed.key
                : null;
        Candidate best = currentBest;
        int checkedCandidates = 0;
        int iterations = 0;

        for (int ring = 0; ring <= maxRing; ring++) {
            List<SpreadCandidate> ringCandidates = new ArrayList<>();
            int ringMinX = Math.max(minRegionX, originRegionX - ring);
            int ringMaxX = Math.min(maxRegionX, originRegionX + ring);
            int ringMinZ = Math.max(minRegionZ, originRegionZ - ring);
            int ringMaxZ = Math.min(maxRegionZ, originRegionZ + ring);

            for (int regionX = ringMinX; regionX <= ringMaxX; regionX++) {
                for (int regionZ = ringMinZ; regionZ <= ringMaxZ; regionZ++) {
                    if (ring > 0
                            && regionX != originRegionX - ring
                            && regionX != originRegionX + ring
                            && regionZ != originRegionZ - ring
                            && regionZ != originRegionZ + ring) {
                        continue;
                    }
                    if ((++iterations & 255) == 0) {
                        checkCancelled(requestGeneration);
                    }

                    ChunkPos chunk = placement.getPotentialStructureChunk(
                            context.seed(),
                            regionX * spacing,
                            regionZ * spacing);
                    if (!placement.isStructureChunk(context.structureState(), chunk.x(), chunk.z(), setKey)) {
                        continue;
                    }

                    ringCandidates.add(new SpreadCandidate(
                            chunk,
                            horizontalDistanceSquaredToChunk(originX, originZ, chunk)));
                }
            }

            ringCandidates.sort(Comparator.comparingDouble(SpreadCandidate::minimumDistanceSquared));
            for (SpreadCandidate candidate : ringCandidates) {
                checkCancelled(requestGeneration);
                if (best != null && candidate.minimumDistanceSquared() > best.distanceSquared()) {
                    break;
                }

                checkedCandidates++;
                Optional<GeneratedSelection> generated = generateSelection(context, plan.set(), candidate.chunkPos());
                if (generated.isEmpty()) {
                    continue;
                }

                GeneratedSelection selection = generated.get();
                if (!context.accepted().containsKey(selection.structure().value())) {
                    continue;
                }
                if (isExcluded(excludedChunks, candidate.chunkPos(), selection.position())) {
                    continue;
                }

                double distanceSquared = horizontalDistanceSquared(originX, originZ, selection.position());
                if (distanceSquared <= radiusSquared
                        && (best == null || distanceSquared < best.distanceSquared())) {
                    best = new Candidate(
                            selection.structure(),
                            selection.position(),
                            candidate.chunkPos(),
                            distanceSquared);
                }
            }

            if (best != null && minimumUnvisitedDistanceSquared(
                    originX,
                    originZ,
                    spacing,
                    minRegionX,
                    maxRegionX,
                    minRegionZ,
                    maxRegionZ,
                    ringMinX,
                    ringMaxX,
                    ringMinZ,
                    ringMaxZ) > best.distanceSquared()) {
                break;
            }
        }

        return new RandomSpreadResult(best, checkedCandidates);
    }

    private RandomSpreadResult searchRings(
            SearchContext context,
            StructureSetPlan plan,
            ConcentricRingsStructurePlacement placement,
            int originX,
            int originZ,
            double radiusSquared,
            Candidate currentBest,
            Set<Long> excludedChunks,
            long requestGeneration) {
        List<ChunkPos> ringPositions = context.structureState().getRingPositionsFor(placement);
        if (ringPositions == null || ringPositions.isEmpty()) {
            return new RandomSpreadResult(currentBest, 0);
        }

        List<SpreadCandidate> candidates = new ArrayList<>();
        for (ChunkPos chunk : ringPositions) {
            checkCancelled(requestGeneration);
            double minimumDistanceSquared = horizontalDistanceSquaredToChunk(originX, originZ, chunk);
            if (minimumDistanceSquared > radiusSquared) {
                continue;
            }
            candidates.add(new SpreadCandidate(chunk, minimumDistanceSquared));
        }
        candidates.sort(Comparator.comparingDouble(SpreadCandidate::minimumDistanceSquared));

        Candidate best = currentBest;
        int checkedCandidates = 0;
        for (SpreadCandidate candidate : candidates) {
            checkCancelled(requestGeneration);
            if (best != null && candidate.minimumDistanceSquared() > best.distanceSquared()) {
                break;
            }

            checkedCandidates++;
            Optional<GeneratedSelection> generated = generateSelection(context, plan.set(), candidate.chunkPos());
            if (generated.isEmpty()) {
                continue;
            }

            GeneratedSelection selection = generated.get();
            if (!context.accepted().containsKey(selection.structure().value())) {
                continue;
            }
            if (isExcluded(excludedChunks, candidate.chunkPos(), selection.position())) {
                continue;
            }

            double distanceSquared = horizontalDistanceSquared(originX, originZ, selection.position());
            if (distanceSquared <= radiusSquared
                    && (best == null || distanceSquared < best.distanceSquared())) {
                best = new Candidate(
                        selection.structure(),
                        selection.position(),
                        candidate.chunkPos(),
                        distanceSquared);
            }
        }
        return new RandomSpreadResult(best, checkedCandidates);
    }

    /** 실제 청크를 만들지 않고 vanilla의 구조물 선택 및 생성 가능 여부만 재현한다. */
    private Optional<GeneratedSelection> generateSelection(
            SearchContext context,
            StructureSet set,
            ChunkPos chunkPos) {
        List<StructureSet.StructureSelectionEntry> options = new ArrayList<>(set.structures());
        WorldgenRandom random = new WorldgenRandom(new LegacyRandomSource(0L));
        random.setLargeFeatureSeed(context.seed(), chunkPos.x(), chunkPos.z());

        int totalWeight = options.stream().mapToInt(StructureSet.StructureSelectionEntry::weight).sum();
        while (!options.isEmpty() && totalWeight > 0) {
            int choice = random.nextInt(totalWeight);
            int selectedIndex = 0;
            for (; selectedIndex < options.size(); selectedIndex++) {
                choice -= options.get(selectedIndex).weight();
                if (choice < 0) {
                    break;
                }
            }

            StructureSet.StructureSelectionEntry selected = options.get(selectedIndex);
            Holder<Structure> structureHolder = selected.structure();
            Structure structure = structureHolder.value();
            HolderSetPredicate validBiome = new HolderSetPredicate(structure.biomes());
            Structure.GenerationContext generationContext = new Structure.GenerationContext(
                    context.registryAccess(),
                    context.generator(),
                    context.biomeSource(),
                    context.randomState(),
                    context.templateManager(),
                    context.seed(),
                    chunkPos,
                    context.heightAccessor(),
                    validBiome::contains);

            Optional<Structure.GenerationStub> stub = structure.findValidGenerationPoint(generationContext);
            if (stub.isPresent()) {
                StructurePiecesBuilder pieces = stub.get().getPiecesBuilder();
                if (!pieces.isEmpty()) {
                    return Optional.of(new GeneratedSelection(structureHolder, stub.get().position()));
                }
            }

            options.remove(selectedIndex);
            totalWeight -= selected.weight();
        }
        return Optional.empty();
    }

    private void checkCancelled(long requestGeneration) {
        if (Thread.currentThread().isInterrupted() || requestGeneration != generation.get()) {
            throw new SearchCancelledException();
        }
    }

    private static double horizontalDistanceSquared(int x, int z, BlockPos position) {
        double dx = position.getX() - x;
        double dz = position.getZ() - z;
        return dx * dx + dz * dz;
    }

    private static double horizontalDistanceSquaredToChunk(int x, int z, ChunkPos chunk) {
        int minX = chunk.getMinBlockX() - GENERATION_POINT_MARGIN_BLOCKS;
        int maxX = chunk.getMaxBlockX() + GENERATION_POINT_MARGIN_BLOCKS;
        int minZ = chunk.getMinBlockZ() - GENERATION_POINT_MARGIN_BLOCKS;
        int maxZ = chunk.getMaxBlockZ() + GENERATION_POINT_MARGIN_BLOCKS;
        double dx = x < minX ? minX - x : x > maxX ? x - maxX : 0.0;
        double dz = z < minZ ? minZ - z : z > maxZ ? z - maxZ : 0.0;
        return dx * dx + dz * dz;
    }

    private static boolean isExcluded(Set<Long> excludedChunks, ChunkPos placementChunk, BlockPos position) {
        if (excludedChunks.isEmpty()) {
            return false;
        }
        if (excludedChunks.contains(chunkKey(placementChunk.x(), placementChunk.z()))) {
            return true;
        }
        return excludedChunks.contains(chunkKey(
                Math.floorDiv(position.getX(), 16),
                Math.floorDiv(position.getZ(), 16)));
    }

    public static long chunkKey(int chunkX, int chunkZ) {
        return ((long) chunkX << 32) ^ (chunkZ & 0xffffffffL);
    }

    private static double minimumUnvisitedDistanceSquared(
            int originX,
            int originZ,
            int spacing,
            int minRegionX,
            int maxRegionX,
            int minRegionZ,
            int maxRegionZ,
            int visitedMinRegionX,
            int visitedMaxRegionX,
            int visitedMinRegionZ,
            int visitedMaxRegionZ) {
        double nearest = Double.POSITIVE_INFINITY;
        long regionSizeBlocks = (long) spacing * 16L;
        long visitedMinBlockX = (long) visitedMinRegionX * regionSizeBlocks;
        long visitedMaxBlockX = ((long) visitedMaxRegionX + 1L) * regionSizeBlocks - 1L;
        long visitedMinBlockZ = (long) visitedMinRegionZ * regionSizeBlocks;
        long visitedMaxBlockZ = ((long) visitedMaxRegionZ + 1L) * regionSizeBlocks - 1L;

        if (visitedMinRegionX > minRegionX) {
            nearest = Math.min(nearest, square(Math.max(0.0,
                    (double) originX - visitedMinBlockX + 1.0 - GENERATION_POINT_MARGIN_BLOCKS)));
        }
        if (visitedMaxRegionX < maxRegionX) {
            nearest = Math.min(nearest, square(Math.max(0.0,
                    visitedMaxBlockX + 1.0 - originX - GENERATION_POINT_MARGIN_BLOCKS)));
        }
        if (visitedMinRegionZ > minRegionZ) {
            nearest = Math.min(nearest, square(Math.max(0.0,
                    (double) originZ - visitedMinBlockZ + 1.0 - GENERATION_POINT_MARGIN_BLOCKS)));
        }
        if (visitedMaxRegionZ < maxRegionZ) {
            nearest = Math.min(nearest, square(Math.max(0.0,
                    visitedMaxBlockZ + 1.0 - originZ - GENERATION_POINT_MARGIN_BLOCKS)));
        }
        return nearest;
    }

    private static double square(double value) {
        return value * value;
    }

    @Override
    public void close() {
        invalidate();
        executor.shutdownNow();
    }

    public record SearchResult(FoundStructure found, int checkedCandidates, long elapsedMillis) {
    }

    public record FoundStructure(
            int x,
            int y,
            int z,
            int chunkX,
            int chunkZ,
            org.bukkit.generator.structure.Structure structure,
            double distanceBlocks) {
    }

    private record SearchContext(
            long seed,
            RegistryAccess registryAccess,
            ChunkGenerator generator,
            BiomeSource biomeSource,
            RandomState randomState,
            ChunkGeneratorStructureState structureState,
            StructureTemplateManager templateManager,
            LevelHeightAccessor heightAccessor,
            Map<Structure, org.bukkit.generator.structure.Structure> accepted,
            List<StructureSetPlan> plans) {
    }

    private record StructureSetPlan(StructureSet set, StructurePlacement placement) {
    }

    private record GeneratedSelection(Holder<Structure> structure, BlockPos position) {
    }

    private record Candidate(
            Holder<Structure> structure,
            BlockPos position,
            ChunkPos chunkPos,
            double distanceSquared) {
    }

    private record RandomSpreadResult(Candidate best, int checkedCandidates) {
    }

    private record SpreadCandidate(ChunkPos chunkPos, double minimumDistanceSquared) {
    }

    private record FixedHeightAccessor(int minY, int height) implements LevelHeightAccessor {
        @Override
        public int getHeight() {
            return height;
        }

        @Override
        public int getMinY() {
            return minY;
        }
    }

    private record HolderSetPredicate(net.minecraft.core.HolderSet<Biome> biomes) {
        boolean contains(Holder<Biome> biome) {
            return biomes.contains(biome);
        }
    }

    public static final class SearchCancelledException extends RuntimeException {
        public SearchCancelledException() {
            super("이전 마이닝 월드의 구조물 검색이 취소되었습니다.");
        }
    }
}

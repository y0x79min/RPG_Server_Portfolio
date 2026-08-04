package org.y0x79min.rPG_Server.slotmachine;

import net.kyori.adventure.key.Key;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.text.object.ObjectContents;
import org.bukkit.Material;
import org.y0x79min.rPG_Server.enhanced.DedicatedEnhanceResource;
import org.y0x79min.rPG_Server.enhanced.EnhanceInfo;

import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.ThreadLocalRandom;

public final class SlotMachineLogic {

    public static final int ROWS = 3;
    public static final int COLS = 6;
    public static final int CELLS = ROWS * COLS;
    public static final int PICK_COUNT = 6;
    public static final int MAX_REWARD_PER_RESOURCE = 3000;
    public static final long MAX_GOLD_REWARD_MULTIPLIER = 1000L;
    public static final long DECAY_MILLIS = 30L * 60L * 1000L;

    private static final Map<Integer, Integer> FACTOR_BY_LENGTH = Map.of(
            3, 2,
            4, 3,
            5, 4,
            6, 5
    );

    private SlotMachineLogic() {
    }

    public static long costForLevel(int level) {
        int safe = Math.max(1, Math.min(60, level));
        return 10L << Math.min(52, safe - 1);
    }

    public static long costForLevel(MachineType type, int level) {
        if (type == MachineType.GOLD) {
            return goldCostForLevel(level);
        }
        return costForLevel(level);
    }

    public static int baseRewardForLevel(int level) {
        return Math.max(1, level);
    }

    public static long baseRewardForLevel(MachineType type, int level) {
        if (type == MachineType.GOLD) {
            return goldBaseRewardForLevel(level);
        }
        return baseRewardForLevel(level);
    }

    public static GeneratedBoard generateBoard() {
        return generateBoard(MachineType.RESOURCE);
    }

    public static GeneratedBoard generateBoard(MachineType machineType) {
        MachineType safeType = machineType == null ? MachineType.RESOURCE : machineType;
        if (safeType == MachineType.GOLD) {
            return generateFullRandomBoard(safeType);
        }

        ThreadLocalRandom random = ThreadLocalRandom.current();
        Symbol[] board = new Symbol[CELLS];
        boolean[] selected = new boolean[CELLS];
        List<Operation> operations = new ArrayList<>();

        for (int step = 1; step <= PICK_COUNT; step++) {
            List<Integer> candidates = new ArrayList<>();
            for (int i = 0; i < selected.length; i++) {
                if (!selected[i]) {
                    candidates.add(i);
                }
            }
            if (candidates.isEmpty()) {
                break;
            }

            int center = candidates.get(random.nextInt(candidates.size()));
            double roll = random.nextDouble();
            OperationType type = OperationType.SINGLE;
            int length = 1;
            int[] targets = new int[]{center};

            if (roll < 0.05) {
                type = OperationType.HORIZONTAL;
                length = 3;
                targets = horizontalTargets(center, length);
            } else if (roll < 0.09) {
                type = OperationType.HORIZONTAL;
                length = 4;
                targets = horizontalTargets(center, length);
            } else if (roll < 0.12) {
                type = OperationType.HORIZONTAL;
                length = 5;
                targets = horizontalTargets(center, length);
            } else if (roll < 0.14) {
                type = OperationType.HORIZONTAL;
                length = 6;
                targets = horizontalTargets(center, length);
            } else if (roll < 0.19) {
                type = OperationType.VERTICAL;
                length = 3;
                targets = verticalTargets(center);
            }

            Symbol symbol = type == OperationType.SINGLE ? randomEqualSymbol(safeType) : randomSelectedSymbol(safeType);
            for (int target : targets) {
                board[target] = symbol;
                selected[target] = true;
            }
            operations.add(new Operation(step, center, type, length, targets, symbol));
        }

        for (int i = 0; i < board.length; i++) {
            if (board[i] == null) {
                board[i] = randomEqualSymbol(safeType);
            }
        }
        return new GeneratedBoard(board, operations);
    }

    private static GeneratedBoard generateFullRandomBoard(MachineType type) {
        Symbol[] board = new Symbol[CELLS];
        for (int i = 0; i < board.length; i++) {
            board[i] = randomEqualSymbol(type);
        }
        return new GeneratedBoard(board, List.of());
    }

    public static List<WinLine> findWins(Symbol[] board) {
        List<WinLine> wins = new ArrayList<>();

        for (int row = 0; row < ROWS; row++) {
            int col = 0;
            while (col < COLS) {
                Symbol symbol = board[idx(row, col)];
                int end = col + 1;
                while (end < COLS && board[idx(row, end)] == symbol) {
                    end++;
                }
                int length = end - col;
                if (length >= 3) {
                    int[] cells = new int[length];
                    for (int c = col; c < end; c++) {
                        cells[c - col] = idx(row, c);
                    }
                    wins.add(new WinLine(symbol, length, cells, Direction.HORIZONTAL));
                }
                col = end;
            }
        }

        for (int col = 0; col < COLS; col++) {
            Symbol a = board[idx(0, col)];
            Symbol b = board[idx(1, col)];
            Symbol c = board[idx(2, col)];
            if (a == b && b == c) {
                wins.add(new WinLine(a, 3, new int[]{idx(0, col), idx(1, col), idx(2, col)}, Direction.VERTICAL));
            }
        }

        for (int col = 0; col <= COLS - ROWS; col++) {
            Symbol downA = board[idx(0, col)];
            Symbol downB = board[idx(1, col + 1)];
            Symbol downC = board[idx(2, col + 2)];
            if (downA == downB && downB == downC) {
                wins.add(new WinLine(downA, 3, new int[]{idx(0, col), idx(1, col + 1), idx(2, col + 2)},
                        Direction.DIAGONAL));
            }

            Symbol upA = board[idx(2, col)];
            Symbol upB = board[idx(1, col + 1)];
            Symbol upC = board[idx(0, col + 2)];
            if (upA == upB && upB == upC) {
                wins.add(new WinLine(upA, 3, new int[]{idx(2, col), idx(1, col + 1), idx(0, col + 2)},
                        Direction.DIAGONAL));
            }
        }

        wins.sort((a, b) -> {
            int orderCompare = Integer.compare(a.symbol().order, b.symbol().order);
            if (orderCompare != 0) {
                return orderCompare;
            }
            return Integer.compare(a.length(), b.length());
        });
        return wins;
    }

    public static RewardResult calculateRewards(Symbol[] board, int level) {
        List<WinLine> wins = findWins(board);
        EnumMap<EnhanceInfo.Res, Integer> rewards = DedicatedEnhanceResource.newMap();
        boolean hasTnt = wins.stream().anyMatch(win -> win.symbol() == Symbol.TNT);

        if (!hasTnt) {
            int baseReward = baseRewardForLevel(level);
            for (EnhanceInfo.Res res : DedicatedEnhanceResource.ORDER) {
                int amount = baseReward;
                boolean won = false;
                for (WinLine win : wins) {
                    if (win.symbol().resource == res) {
                        amount *= FACTOR_BY_LENGTH.getOrDefault(win.length(), 1);
                        won = true;
                    }
                }
                if (won) {
                    rewards.put(res, Math.min(MAX_REWARD_PER_RESOURCE, amount));
                }
            }
        }

        boolean jackpot = true;
        for (int i = 1; i < board.length; i++) {
            if (board[i] != board[0]) {
                jackpot = false;
                break;
            }
        }
        return new RewardResult(wins, rewards, hasTnt, jackpot);
    }

    public static RewardResult calculateRewards(MachineType machineType, Symbol[] board, int level) {
        MachineType safeType = machineType == null ? MachineType.RESOURCE : machineType;
        if (safeType == MachineType.RESOURCE) {
            return calculateRewards(board, level);
        }

        List<WinLine> wins = findWins(board);
        EnumMap<EnhanceInfo.Res, Integer> rewards = DedicatedEnhanceResource.newMap();
        boolean hasTnt = wins.stream().anyMatch(win -> win.symbol() == Symbol.TNT);
        long goldReward = 0L;
        if (!hasTnt) {
            List<WinLine> coinWins = wins.stream()
                    .filter(win -> win.symbol().isGoldCoin())
                    .sorted((a, b) -> Integer.compare(a.length(), b.length()))
                    .toList();
            if (!coinWins.isEmpty()) {
                long baseReward = baseRewardForLevel(MachineType.GOLD, level);
                long cap = safeMultiply(baseReward, MAX_GOLD_REWARD_MULTIPLIER);
                long totalMultiplier = 0L;
                for (WinLine win : coinWins) {
                    totalMultiplier = Math.min(MAX_GOLD_REWARD_MULTIPLIER,
                            totalMultiplier + FACTOR_BY_LENGTH.getOrDefault(win.length(), 1));
                }
                goldReward = Math.min(cap, safeMultiply(baseReward, totalMultiplier));
            }
        }

        boolean jackpot = true;
        for (int i = 1; i < board.length; i++) {
            if (board[i] != board[0]) {
                jackpot = false;
                break;
            }
        }
        return new RewardResult(wins, rewards, hasTnt, jackpot, goldReward);
    }

    public static String encodeBoard(Symbol[] board) {
        if (board == null || board.length != CELLS) {
            return "";
        }
        StringBuilder sb = new StringBuilder(CELLS);
        for (Symbol symbol : board) {
            sb.append(symbol == null ? Symbol.LEATHER.code : symbol.code);
        }
        return sb.toString();
    }

    public static Symbol[] decodeBoard(String raw) {
        return decodeBoard(MachineType.RESOURCE, raw);
    }

    public static Symbol[] decodeBoard(MachineType machineType, String raw) {
        MachineType safeType = machineType == null ? MachineType.RESOURCE : machineType;
        Symbol[] board = new Symbol[CELLS];
        if (raw == null || raw.length() < CELLS) {
            Symbol[] symbols = symbolsFor(safeType);
            for (int i = 0; i < CELLS; i++) {
                board[i] = symbols[i % symbols.length];
            }
            return board;
        }
        for (int i = 0; i < CELLS; i++) {
            Symbol symbol = Symbol.fromCode(raw.charAt(i));
            board[i] = symbol.matches(safeType) ? symbol : symbolsFor(safeType)[i % symbolsFor(safeType).length];
        }
        return board;
    }

    public static String resetTimeText(long nextDecayAtMillis, int level) {
        if (level <= 1 || nextDecayAtMillis <= 0L) {
            return "정지";
        }
        long resetAt = nextDecayAtMillis + DECAY_MILLIS * Math.max(0, level - 2);
        return java.time.format.DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss")
                .withZone(java.time.ZoneId.of("Asia/Seoul"))
                .format(java.time.Instant.ofEpochMilli(resetAt));
    }

    public static int normalizeLevel(PlayerSlotState state, long nowMillis) {
        if (state.level() <= 1 || state.nextDecayAtMillis() <= 0L) {
            return 1;
        }
        int level = state.level();
        long next = state.nextDecayAtMillis();
        while (level > 1 && nowMillis > next) {
            level--;
            if (level <= 1) {
                next = 0L;
                break;
            }
            next += DECAY_MILLIS;
        }
        state.set(level, next);
        return level;
    }

    public static void increaseLevelAfterReward(PlayerSlotState state, long nowMillis) {
        if (state.level() <= 1 && state.nextDecayAtMillis() <= 0L) {
            state.set(2, nowMillis + DECAY_MILLIS);
            return;
        }
        state.set(state.level() + 1, state.nextDecayAtMillis());
    }

    public static int idx(int row, int col) {
        return row * COLS + col;
    }

    private static int[] horizontalTargets(int centerIndex, int length) {
        int row = centerIndex / COLS;
        int col = centerIndex % COLS;
        int safeLength = Math.max(3, Math.min(COLS, length));
        int leftSpan = (safeLength - 1) / 2;
        int startCol = Math.max(0, Math.min(COLS - safeLength, col - leftSpan));
        int[] targets = new int[safeLength];
        for (int offset = 0; offset < safeLength; offset++) {
            targets[offset] = idx(row, startCol + offset);
        }
        return targets;
    }

    private static int[] verticalTargets(int centerIndex) {
        int col = centerIndex % COLS;
        return new int[]{idx(0, col), idx(1, col), idx(2, col)};
    }

    private static Symbol randomEqualSymbol(MachineType type) {
        Symbol[] values = symbolsFor(type);
        return values[ThreadLocalRandom.current().nextInt(values.length)];
    }

    private static Symbol randomSelectedSymbol(MachineType type) {
        Symbol[] values = symbolsFor(type);
        int nonTntCount = values.length - 1;
        int roll = ThreadLocalRandom.current().nextInt(nonTntCount * 2 + 1);
        if (roll == nonTntCount * 2) {
            return Symbol.TNT;
        }
        return values[roll / 2];
    }

    public static Symbol[] symbolsFor(MachineType type) {
        return type == MachineType.GOLD ? Symbol.GOLD_SYMBOLS : Symbol.RESOURCE_SYMBOLS;
    }

    private static long safeMultiply(long value, long factor) {
        if (value <= 0L || factor <= 0L) {
            return 0L;
        }
        if (value > Long.MAX_VALUE / factor) {
            return Long.MAX_VALUE;
        }
        return value * factor;
    }

    private static long goldBaseRewardForLevel(int level) {
        return Math.max(1L, goldCostForLevel(level) / 3L);
    }

    private static long goldCostForLevel(int level) {
        int safeLevel = Math.max(1, level);
        return safeMultiply(1000L, safeLevel);
    }

    public enum MachineType {
        RESOURCE("자원"),
        GOLD("골드");

        private final String korean;

        MachineType(String korean) {
            this.korean = korean;
        }

        public String korean() {
            return korean;
        }

        public static MachineType parse(String raw) {
            if (raw == null) {
                return RESOURCE;
            }
            return switch (raw.toLowerCase(Locale.ROOT)) {
                case "골드", "gold", "money", "돈" -> GOLD;
                default -> RESOURCE;
            };
        }
    }

    public enum Symbol {
        LEATHER('A', 0, "가죽", EnhanceInfo.Res.LEATHER, Material.LEATHER),
        WOOD('B', 1, "나무", EnhanceInfo.Res.WOOD, Material.OAK_LOG),
        STONE('C', 2, "매끄러운 돌", EnhanceInfo.Res.STONE, Material.SMOOTH_STONE),
        COPPER('D', 3, "구리", EnhanceInfo.Res.COPPER, Material.COPPER_INGOT),
        IRON('E', 4, "철", EnhanceInfo.Res.IRON, Material.IRON_INGOT),
        GOLD('F', 5, "금", EnhanceInfo.Res.GOLD, Material.GOLD_INGOT),
        DIAMOND('G', 6, "다이아", EnhanceInfo.Res.DIAMOND, Material.DIAMOND),
        NETHER('H', 7, "네더", EnhanceInfo.Res.NETHER, Material.NETHERITE_INGOT),
        TNT('I', 99, "TNT", null, Material.TNT),
        RED_GOLD('J', 10, "빨강 골드", null, Material.GOLD_INGOT, NamedTextColor.RED),
        YELLOW_GOLD('K', 11, "노랑 골드", null, Material.GOLD_INGOT, NamedTextColor.YELLOW),
        GREEN_GOLD('L', 12, "초록 골드", null, Material.GOLD_INGOT, NamedTextColor.GREEN),
        BLUE_GOLD('M', 13, "파랑 골드", null, Material.GOLD_INGOT, NamedTextColor.BLUE),
        PURPLE_GOLD('N', 14, "보라 골드", null, Material.GOLD_INGOT, NamedTextColor.LIGHT_PURPLE);

        private static final Symbol[] RESOURCE_SYMBOLS = {
                LEATHER, WOOD, STONE, COPPER, IRON, GOLD, DIAMOND, NETHER, TNT
        };
        private static final Symbol[] GOLD_SYMBOLS = {
                RED_GOLD, YELLOW_GOLD, GREEN_GOLD, BLUE_GOLD, PURPLE_GOLD, TNT
        };

        private final char code;
        private final int order;
        private final String displayName;
        private final EnhanceInfo.Res resource;
        private final Material material;
        private final NamedTextColor coinColor;

        Symbol(char code, int order, String displayName, EnhanceInfo.Res resource, Material material) {
            this(code, order, displayName, resource, material, null);
        }

        Symbol(char code, int order, String displayName, EnhanceInfo.Res resource, Material material,
                NamedTextColor coinColor) {
            this.code = code;
            this.order = order;
            this.displayName = displayName;
            this.resource = resource;
            this.material = material;
            this.coinColor = coinColor;
        }

        public String displayName() {
            return displayName;
        }

        public EnhanceInfo.Res resource() {
            return resource;
        }

        public Material material() {
            return material;
        }

        public boolean isGoldCoin() {
            return coinColor != null;
        }

        public boolean matches(MachineType type) {
            if (this == TNT) {
                return true;
            }
            return type == MachineType.GOLD ? isGoldCoin() : resource != null;
        }

        public Component sprite() {
            if (coinColor != null) {
                return Component.text("💰", coinColor).decoration(net.kyori.adventure.text.format.TextDecoration.BOLD,
                        false);
            }
            if (resource != null) {
                return DedicatedEnhanceResource.sprite(resource).decoration(net.kyori.adventure.text.format.TextDecoration.BOLD, false);
            }
            return Component.object(ObjectContents.sprite(
                    Key.key("minecraft", "blocks"),
                    Key.key("minecraft", "block/tnt_side")
            )).color(NamedTextColor.WHITE);
        }

        public static Symbol fromCode(char code) {
            char upper = Character.toUpperCase(code);
            for (Symbol symbol : values()) {
                if (symbol.code == upper) {
                    return symbol;
                }
            }
            return LEATHER;
        }
    }

    public enum OperationType {
        SINGLE,
        HORIZONTAL,
        VERTICAL
    }

    public enum Direction {
        HORIZONTAL,
        VERTICAL,
        DIAGONAL
    }

    public record GeneratedBoard(Symbol[] board, List<Operation> operations) {
    }

    public record Operation(int step, int center, OperationType type, int length, int[] targets, Symbol symbol) {
    }

    public record WinLine(Symbol symbol, int length, int[] cells, Direction direction) {
    }

    public record RewardResult(List<WinLine> wins,
                               EnumMap<EnhanceInfo.Res, Integer> rewards,
                               boolean hasTnt,
                               boolean jackpot,
                               long goldReward) {
        public RewardResult(List<WinLine> wins, EnumMap<EnhanceInfo.Res, Integer> rewards, boolean hasTnt,
                boolean jackpot) {
            this(wins, rewards, hasTnt, jackpot, 0L);
        }
    }

    public static final class PlayerSlotState {
        private int level;
        private long nextDecayAtMillis;

        public PlayerSlotState(int level, long nextDecayAtMillis) {
            this.level = Math.max(1, level);
            this.nextDecayAtMillis = Math.max(0L, nextDecayAtMillis);
        }

        public int level() {
            return level;
        }

        public long nextDecayAtMillis() {
            return nextDecayAtMillis;
        }

        public void set(int level, long nextDecayAtMillis) {
            this.level = Math.max(1, level);
            this.nextDecayAtMillis = this.level <= 1 ? 0L : Math.max(0L, nextDecayAtMillis);
        }
    }
}

package org.y0x79min.rPG_Server;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.serializer.legacy.LegacyComponentSerializer;
import org.bukkit.Bukkit;
import org.bukkit.entity.Player;
import org.bukkit.scheduler.BukkitRunnable;
import org.bukkit.scheduler.BukkitTask;

import java.util.List;

public class InGameTipManager {

        private final RPG_Server plugin;
        private BukkitTask task;
        private int index = 0;

        private static final long TIP_INTERVAL_TICKS = 20L * 60L * 5L; // 3분

        private final List<List<String>> tips = List.of(
                        List.of(
                                        "§7[§e인게임 TIP§7]",
                                        "§f몬스터의 레벨이 나보다 높으면",
                                        "§6§l레벨 차이 1당 내 최종 데미지가 2%씩 감소§f합니다."),
                        List.of(
                                        "§7[§e인게임 TIP§7]",
                                        "§f몬스터의 레벨이 나보다 낮으면",
                                        "§6§l레벨 차이 1당 몬스터 방어력을 3%씩 무시§f합니다."),
                        List.of(
                                        "§7[§e인게임 TIP§7]",
                                        "§f레벨 범위 몬스터는 나의 레벨과 차이가 §6§l아래로 " + 11 + " 위로 " + 21 + "미만인 §f몬스터 입니다.",
                                        "§6§l웬만한 이벤트와 보너스 보상은 레벨 범위 몬스터 한테만 적용됩니다.",
                                        "§7레벨범위보다 낮은 몬스터는 전리품을 높은 몬스터는 경험치를 얻을 수 없고 자신보다 높은 레벨의 몬스터에게선 추가 경험치가 1.5배까지 적용됩니다"),
                        List.of(
                                        "§7[§e인게임 TIP§7]",
                                        "§f몬스터 처치 하고 나온 전리품은",
                                        "§6§l가장 많은 데미지를 준 플레이어만 획득§f할 수 있습니다.",
                                        "§f소유 시간은 1분이고 시간이 지나면 다른 플레이어도 주울 수 있으니 빠르게 챙기세요."),
                        List.of(
                                        "§7[§e인게임 TIP§7]",
                                        "§f스킬 경험치는 레벨 범위 몬스터에게 데미지를 입히면",
                                        "§6§l스킬 시전당 스킬 경험치가 최대 1씩 오릅니다."),
                        List.of(
                                        "§7[§e인게임 TIP§7]",
                                        "§f공격 속도는 일반 공격뿐 아니라",
                                        "§6§l활 공격과 일부 활 스킬 데미지§f에도 영향을 줍니다."),
                        List.of(
                                        "§7[§e인게임 TIP§7]",
                                        "§f마나를 사용하면 5초 동안 §6§l마나 재생이 막힙니다."),
                        List.of(
                                        "§7[§e인게임 TIP§7]",
                                        "§f피격 후 5초 동안 §6§l체력 재생이 막힙니다.",
                                        "§f체력 재생은 포만감으로 체력회복시 적용됩니다."),
                        List.of(
                                        "§7[§e인게임 TIP§7]",
                                        "§f귀속 장비의 장비 강화 효과는",
                                        "§6§l아이템 소유자만 적용§f됩니다.",
                                        "§f다른 사람의 장비를 착용해도 강화 효과는 적용되지 않습니다."),
                        List.of(
                                        "§7[§e인게임 TIP§7]",
                                        "§f보스 영혼은 하급, 중급, 상급, 완전체로 나뉘고",
                                        "§6§l하급은 보스 레벨의 30%~50%§f, 중급은 보스 레벨의 60%~70%",
                                        "§6§l상급은 80%~90%§f, 완전체는 보스 레벨 100%를 반영한 스탯이 오릅니다."),
                        List.of(
                                        "§7[§e인게임 TIP§7]",
                                        "§f마이닝 월드는 주기적으로 초기화됩니다.",
                                        "§6§l중요한 건축물이나 아이템을 방치하지 마세요.",
                                        "§f자원 채집은 마이닝 월드를 활용하는 것이 좋습니다."),
                        List.of(
                                        "§7[§e인게임 TIP§7]",
                                        "§f듣기 싫은 채팅을 하는 사람이 있다면 채팅의 닉네임을 클릭하여",
                                        "§6§l프로필을 열고 차단 버튼을 누르세요! /프로필 [닉네임] 명령어도 가능합니다."),
                        List.of(
                                        "§7[§e인게임 TIP§7]",
                                        "§f채팅에 {hand}를 치면 그 부분이 들고있는 아이템을 표시합니다.\n§7키보드 p 오른쪽에 있는 {  }괄호 입니다."),
                        List.of(
                                        "§7[§e인게임 TIP§7]",
                                        "§f낚시대를 들고 웅크리기와 우클릭을 같이하면 원격 상점이 열립니다. 단 직접 판매하는것보다 수수료가 발생합니다."),
                        List.of(
                                        "§7[§e인게임 TIP§7]",
                                        "§f분실물 보관함이 가득차면 오래된거부터 삭제됩니다."),
                        List.of(
                                        "§7[§e인게임 TIP§7]",
                                        "§f/쓰레기통, /쓰레기, /trash 명령어로 쓰레기통을 열 수 있습니다."),
                        List.of(
                                        "§7[§e인게임 TIP§7]",
                                        "§f잠수중인 관리자 달숲을 때려보세요. 운이 (심하게)좋다면 펫, 스킬 뽑기권이 뜬다는 전설이..."),

                        List.of(
                                        "§7[§e인게임 TIP§7]",
                                        "§f마을 곳곳에 숨겨진 보물을 찾아보세요. (우클릭으로 블럭을 우클릭 하면 획득 됩니다.)"));

        public InGameTipManager(RPG_Server plugin) {
                this.plugin = plugin;
        }

        public void start() {
                stop();

                task = new BukkitRunnable() {
                        @Override
                        public void run() {
                                if (Bukkit.getOnlinePlayers().isEmpty()) {
                                        return;
                                }

                                broadcastNextTip();
                        }
                }.runTaskTimer(plugin, TIP_INTERVAL_TICKS, TIP_INTERVAL_TICKS);
        }

        public void stop() {
                if (task != null) {
                        task.cancel();
                        task = null;
                }
        }

        public void broadcastNextTip() {
                if (tips.isEmpty())
                        return;

                List<String> tip = tips.get(index);
                index++;

                if (index >= tips.size()) {
                        index = 0;
                }

                for (Player player : Bukkit.getOnlinePlayers()) {
                        for (String line : tip) {
                                player.sendMessage(legacy(line));
                        }

                }
        }

        private Component legacy(String text) {
                return LegacyComponentSerializer.legacySection().deserialize(text);
        }
}

/*
 * Copyright (c) 2026 unknowIfGuestInDream.
 * All rights reserved.
 *
 * Redistribution and use in source and binary forms, with or without
 * modification, are permitted provided that the following conditions are met:
 *     * Redistributions of source code must retain the above copyright
 * notice, this list of conditions and the following disclaimer.
 *     * Redistributions in binary form must reproduce the above copyright
 * notice, this list of conditions and the following disclaimer in the
 * documentation and/or other materials provided with the distribution.
 *     * Neither the name of unknowIfGuestInDream, any associated website, nor the
 * names of its contributors may be used to endorse or promote products
 * derived from this software without specific prior written permission.
 *
 * THIS SOFTWARE IS PROVIDED BY THE COPYRIGHT HOLDERS AND CONTRIBUTORS "AS IS" AND
 * ANY EXPRESS OR IMPLIED WARRANTIES, INCLUDING, BUT NOT LIMITED TO, THE IMPLIED
 * WARRANTIES OF MERCHANTABILITY AND FITNESS FOR A PARTICULAR PURPOSE ARE
 * DISCLAIMED. IN NO EVENT SHALL UNKNOWIFGUESTINDREAM BE LIABLE FOR ANY
 * DIRECT, INDIRECT, INCIDENTAL, SPECIAL, EXEMPLARY, OR CONSEQUENTIAL DAMAGES
 * (INCLUDING, BUT NOT LIMITED TO, PROCUREMENT OF SUBSTITUTE GOODS OR SERVICES;
 * LOSS OF USE, DATA, OR PROFITS; OR BUSINESS INTERRUPTION) HOWEVER CAUSED AND
 * ON ANY THEORY OF LIABILITY, WHETHER IN CONTRACT, STRICT LIABILITY, OR TORT
 * (INCLUDING NEGLIGENCE OR OTHERWISE) ARISING IN ANY WAY OUT OF THE USE OF THIS
 * SOFTWARE, EVEN IF ADVISED OF THE POSSIBILITY OF SUCH DAMAGE.
 */
package com.tlcsdm.game.daliandagunzifx.ai;

import com.tlcsdm.game.daliandagunzifx.ai.AISelfPlayHarness.RoundOutcome;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * AI 自对弈评估测试（对应 issue「AI 自动评估」第 7 节与审计 TEST-02）。
 * <p>
 * 本测试用 {@link AISelfPlayHarness} 无头驱动完整对局，验证：
 * <ol>
 *   <li><strong>可复现</strong>：固定种子 → 完全一致的结果（TEST-04）；</li>
 *   <li><strong>规则不变量</strong>：对局正常完赛、无非法出牌、分数合理；</li>
 *   <li><strong>可测量的难度差异</strong>（第 5 节）：在相同发牌下，更强 AI 作为抓分方
 *       能稳定抓到不少于更弱 AI 的分数（配对比较，低方差），并打印胜率/均分/思考时间表，
 *       使「AI 优化以测试结果为依据」可持续回归。</li>
 * </ol>
 */
class AISelfPlayTest {

    private static final AILevel[] ALL_EASY =
        {AILevel.EASY, AILevel.EASY, AILevel.EASY, AILevel.EASY};

    @Test
    void testRoundOutcomeIsReproducibleWithFixedSeed() {
        // 迭代预算取较小值，确保「迭代数」而非墙钟成为搜索的绑定约束，使结果与机器速度无关、完全可复现。
        AILevel[] seats = {AILevel.HARD, AILevel.MEDIUM, AILevel.HARD, AILevel.MEDIUM};
        RoundOutcome a = AISelfPlayHarness.playRound(seats, 20260101L, true, 0, 50);
        RoundOutcome b = AISelfPlayHarness.playRound(seats, 20260101L, true, 0, 50);

        assertEquals(a.winningTeam(), b.winningTeam(), "相同种子应得到相同胜方");
        assertEquals(a.defenderPoints(), b.defenderPoints(), "相同种子应得到相同抓分");
        assertEquals(a.tricks(), b.tricks(), "相同种子应得到相同墩数");
        assertEquals(a.invalidPlays(), b.invalidPlays());
        assertEquals(a.trumpSuit(), b.trumpSuit(), "相同种子应得到相同主牌花色");
    }

    @Test
    void testRoundsAreRuleConsistentAndComplete() {
        AILevel[][] configs = {
            ALL_EASY,
            {AILevel.MEDIUM, AILevel.MEDIUM, AILevel.MEDIUM, AILevel.MEDIUM},
            {AILevel.HARD, AILevel.EASY, AILevel.HARD, AILevel.EASY},
        };
        for (AILevel[] seats : configs) {
            for (int s = 0; s < 4; s++) {
                RoundOutcome o = AISelfPlayHarness.playRound(seats, 777L + s, true, s % 4, 60);
                // calculateRoundResult 只在 ROUND_END 阶段可成功返回，故能正常返回即代表对局完赛
                assertEquals(0, o.invalidPlays(),
                    "AI 不应产生非法出牌（座位=" + java.util.Arrays.toString(seats) + " 种子=" + (777L + s) + "）");
                assertTrue(o.defenderPoints() >= 0 && o.defenderPoints() <= 400,
                    "抓分应在合理范围: " + o.defenderPoints());
                // 每人 39 张、每墩每人出 1-3 张，故墩数应落在 [13, 39]
                assertTrue(o.tricks() >= 13 && o.tricks() <= 39, "墩数应在 [13,39]: " + o.tricks());
                assertTrue(o.winningTeam() == 0 || o.winningTeam() == 1);
            }
        }
    }

    @Test
    void testSameDifficultyAcrossSeatsAndTeamsIsConsistentAndReproducible() {
        // 覆盖「同难度 AI 的不同座位与队伍组合」（issue 第 7 节）：每档难度各四人，
        // 让庄家轮转到全部 4 个座位（庄家属 0/1 两队各 2 次），校验每种组合都能正常完赛、
        // 无非法出牌，且固定种子完全可复现（与座位/队伍无关的公平性与确定性）。
        for (AILevel level : AILevel.values()) {
            AILevel[] seats = {level, level, level, level};
            for (int dealer = 0; dealer < 4; dealer++) {
                long seed = 31000L + dealer;
                RoundOutcome a = AISelfPlayHarness.playRound(seats, seed, true, dealer, 60);
                RoundOutcome b = AISelfPlayHarness.playRound(seats, seed, true, dealer, 60);
                assertEquals(0, a.invalidPlays(),
                    "同难度 " + level + " 庄家座位 " + dealer + " 不应有非法出牌");
                assertTrue(a.tricks() >= 13 && a.tricks() <= 39);
                assertEquals(a.defenderPoints(), b.defenderPoints(),
                    "同难度 " + level + " 座位 " + dealer + " 固定种子应可复现");
                assertEquals(a.winningTeam(), b.winningTeam());
            }
        }
    }

    @Test
    void testStrongerDefendersAreMeasurablyBetter() {
        // 配对比较：同一副牌、team0 = EasyAI 坐庄跑分，仅替换 team1(抓分方)的难度。
        // 控制发牌后隔离「抓分」技能，方差远低于胜负二元统计，是「可测量难度差异」的稳健指标。
        AILevel[] defEasy = {AILevel.EASY, AILevel.EASY, AILevel.EASY, AILevel.EASY};
        AILevel[] defMedium = {AILevel.EASY, AILevel.MEDIUM, AILevel.EASY, AILevel.MEDIUM};
        AILevel[] defHard = {AILevel.EASY, AILevel.HARD, AILevel.EASY, AILevel.HARD};

        int n = 12;
        long baseSeed = 42000L;
        long sumEasy = 0;
        long sumMedium = 0;
        long sumHard = 0;
        int winEasy = 0;
        int winMedium = 0;
        int winHard = 0;
        List<Long> hardNanos = new ArrayList<>();

        for (int s = 0; s < n; s++) {
            long seed = baseSeed + s;
            RoundOutcome e = AISelfPlayHarness.playRound(defEasy, seed, true, 0, 100);
            RoundOutcome m = AISelfPlayHarness.playRound(defMedium, seed, true, 0, 100);
            RoundOutcome h = AISelfPlayHarness.playRound(defHard, seed, true, 0, 100);
            sumEasy += e.defenderPoints();
            sumMedium += m.defenderPoints();
            sumHard += h.defenderPoints();
            if (e.winningTeam() == 1) winEasy++;
            if (m.winningTeam() == 1) winMedium++;
            if (h.winningTeam() == 1) winHard++;
            // 收集 Hard 座位的决策耗时用于思考时间统计
            hardNanos.addAll(h.decisionNanosBySeat().get(1));
            hardNanos.addAll(h.decisionNanosBySeat().get(3));
        }

        double avgEasy = sumEasy / (double) n;
        double avgMedium = sumMedium / (double) n;
        double avgHard = sumHard / (double) n;
        System.out.println("==== AI 自对弈评估（抓分方配对，n=" + n + " 副相同发牌）====");
        System.out.printf("Easy   抓分方: 均分=%.1f, 抓分胜=%d/%d%n", avgEasy, winEasy, n);
        System.out.printf("Medium 抓分方: 均分=%.1f, 抓分胜=%d/%d%n", avgMedium, winMedium, n);
        System.out.printf("Hard   抓分方: 均分=%.1f, 抓分胜=%d/%d%n", avgHard, winHard, n);
        System.out.printf("Hard 思考时间: 平均=%.2fms, P95=%.2fms, 最大=%.2fms（迭代上限=100）%n",
            avgMillis(hardNanos), percentileMillis(hardNanos, 95), maxMillis(hardNanos));

        // 可测量的策略质量差异（issue 第 5 节）：在相同发牌下，Medium/Hard 作为抓分方必须
        // 显著多抓分（而非与 Easy 持平）。实测约多 13 分/局（9%+），此处要求至少多抓 3 分/局，
        // 既留足噪声裕度，又能在「难度趋同/更强档劣化」时失败——这正是评审指出的「允许得分相同」缺陷修复。
        long measurableMargin = n * 3L;
        assertTrue(sumMedium >= sumEasy + measurableMargin,
            "Medium 抓分方总分(" + sumMedium + ")应显著高于 Easy(" + sumEasy + ")，差距≥" + measurableMargin);
        assertTrue(sumHard >= sumEasy + measurableMargin,
            "Hard 抓分方总分(" + sumHard + ")应显著高于 Easy(" + sumEasy + ")，差距≥" + measurableMargin);
        // Hard 的明显单张跟牌场景已改走 MediumAI（带记牌器），其抓分不应明显低于 Medium，
        // 守卫「Hard 必须是最强」的核心要求（防止回退到仅用 EasyAI 启发式的旧实现）。
        assertTrue(sumHard >= sumMedium * 0.9,
            "Hard 抓分方总分(" + sumHard + ")不应明显低于 Medium(" + sumMedium + ")");
    }

    private static double avgMillis(List<Long> nanos) {
        if (nanos.isEmpty()) {
            return 0;
        }
        long sum = 0;
        for (long v : nanos) {
            sum += v;
        }
        return sum / (double) nanos.size() / 1e6;
    }

    private static double maxMillis(List<Long> nanos) {
        long max = 0;
        for (long v : nanos) {
            max = Math.max(max, v);
        }
        return max / 1e6;
    }

    private static double percentileMillis(List<Long> nanos, int percentile) {
        if (nanos.isEmpty()) {
            return 0;
        }
        List<Long> sorted = new ArrayList<>(nanos);
        sorted.sort(Long::compareTo);
        int idx = (int) Math.ceil(percentile / 100.0 * sorted.size()) - 1;
        idx = Math.max(0, Math.min(sorted.size() - 1, idx));
        return sorted.get(idx) / 1e6;
    }
}

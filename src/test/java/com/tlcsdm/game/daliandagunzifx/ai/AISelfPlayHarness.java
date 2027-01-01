/*
 * Copyright (c) 2027 unknowIfGuestInDream.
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

import com.tlcsdm.game.daliandagunzifx.engine.GameEngine;
import com.tlcsdm.game.daliandagunzifx.engine.Player;
import com.tlcsdm.game.daliandagunzifx.engine.RoundResult;
import com.tlcsdm.game.daliandagunzifx.engine.TrumpInfo;
import com.tlcsdm.game.daliandagunzifx.model.Card;
import com.tlcsdm.game.daliandagunzifx.model.Rank;
import com.tlcsdm.game.daliandagunzifx.model.Suit;
import com.tlcsdm.game.daliandagunzifx.tracker.CardTracker;

import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.Random;

/**
 * AI 自对弈评估框架（对应 issue「AI 自动评估」第 7 节与审计 TEST-02）。
 * <p>
 * 在<strong>无 UI</strong>的前提下，用四个 AI 策略（每座一档）驱动引擎完成一整局，
 * 统计胜负、抓分、决策耗时与无效出牌，作为「AI 优化必须以测试结果为依据」的量化基线。
 * 全程以注入的随机种子控制发牌与 {@link HardAI} 搜索，<strong>固定种子即可完全复现</strong>，
 * 便于回归与「优化前后对比」。
 * <p>
 * 说明：
 * <ul>
 *   <li>座位 0/2 为 0 队，1/3 为 1 队（与 {@link Player#getTeam()} 一致）。</li>
 *   <li>仅进行<strong>单局</strong>自对弈（级牌固定为初始 3）。跨局升级写回引擎属审计 RULE-01
 *       的未决问题（文档/代码存在歧义），本框架不触碰，以免「自行选择一种实现覆盖其他实现」。</li>
 *   <li>记牌器为全体 AI 共享（公开信息），更新逻辑与 {@code GameScreen.executePlayMulti} 一致。</li>
 * </ul>
 */
public final class AISelfPlayHarness {

    /** 自对弈中 {@link HardAI} 的默认迭代预算（远小于生产默认，保证测试快速且可复现）。 */
    public static final int DEFAULT_HARD_ITERATIONS = 120;

    private AISelfPlayHarness() {
    }

    /**
     * 单局自对弈结果（值对象，纯统计，便于测试断言与聚合）。
     *
     * @param winningTeam         获胜队伍（0/1）
     * @param declarerWins        庄家队是否获胜
     * @param defenderPoints      闲家（抓分方）总得分
     * @param dealerIndex         庄家座位
     * @param trumpSuit           主牌花色（可能为 {@code null}，表示无花色主，仅理论）
     * @param tricks              完成的墩数
     * @param invalidPlays        AI 返回非法出牌而被兜底替换的次数（期望为 0）
     * @param decisionNanosBySeat 每座位各次策略决策耗时（纳秒）列表，涵盖叫主/埋底/出牌全部决策，
     *                            用于聚合平均/分位思考时间
     */
    public record RoundOutcome(int winningTeam, boolean declarerWins, int defenderPoints,
                               int dealerIndex, Suit trumpSuit, int tricks, int invalidPlays,
                               List<List<Long>> decisionNanosBySeat) {
    }

    /**
     * 用四个指定难度的 AI 进行一局自对弈。{@link HardAI} 使用 {@link #DEFAULT_HARD_ITERATIONS}
     * 迭代预算并以 {@code seed} 派生的种子保证可复现。
     *
     * @param seatLevels  四个座位的难度（长度必须为 4）
     * @param seed        随机种子（控制发牌与 Hard 搜索）
     * @param liveBang    是否活棒
     * @param dealerIndex 庄家座位（0-3）
     * @return 单局统计结果
     */
    public static RoundOutcome playRound(AILevel[] seatLevels, long seed, boolean liveBang,
                                         int dealerIndex) {
        return playRound(seatLevels, seed, liveBang, dealerIndex, DEFAULT_HARD_ITERATIONS);
    }

    /**
     * 用四个指定难度的 AI 进行一局自对弈（可指定 Hard 迭代预算）。
     *
     * @param hardIterations {@link HardAI} 的 ISMCTS 迭代预算
     */
    public static RoundOutcome playRound(AILevel[] seatLevels, long seed, boolean liveBang,
                                         int dealerIndex, int hardIterations) {
        if (seatLevels == null || seatLevels.length != 4) {
            throw new IllegalArgumentException("seatLevels 长度必须为 4");
        }
        Player[] players = new Player[]{
            new Player(0, "P0", false),
            new Player(1, "P1", false),
            new Player(2, "P2", false),
            new Player(3, "P3", false)
        };
        GameEngine engine = new GameEngine(players);
        engine.setLiveBang(liveBang);

        // 共享记牌器：模拟真实对局中公开信息对所有 AI 可见
        CardTracker tracker = new CardTracker();
        AIStrategy[] strategies = new AIStrategy[4];
        for (int i = 0; i < 4; i++) {
            strategies[i] = createStrategy(seatLevels[i], tracker, seed * 31 + i, hardIterations);
        }
        EasyAI fallback = new EasyAI();

        engine.startNewRound(new Random(seed));

        // 决策耗时按座位收集（涵盖叫主/埋底/出牌所有策略决策，便于统计平均/P95 思考时间）
        List<List<Long>> decisionNanos = new ArrayList<>(4);
        for (int i = 0; i < 4; i++) {
            decisionNanos.add(new ArrayList<>());
        }

        // 叫主：庄家按策略选主，无合适花色则兜底选手中最多的花色
        Player dealer = players[dealerIndex];
        Rank trumpRank = engine.getTeamLevels()[dealer.getTeam()];
        long trumpT0 = System.nanoTime();
        Suit trumpSuit = strategies[dealerIndex].chooseTrumpSuit(dealer, trumpRank, 1);
        decisionNanos.get(dealerIndex).add(System.nanoTime() - trumpT0);
        if (trumpSuit == null) {
            trumpSuit = mostCommonSuit(dealer);
        }
        engine.declareTrump(dealerIndex, trumpSuit);

        // 埋底：庄家从 45 张（39+6 底牌）中埋 6 张
        long kittyT0 = System.nanoTime();
        List<Card> kitty = strategies[dealerIndex].chooseKittyCards(dealer, engine.getKitty(),
            engine.getTrumpInfo());
        decisionNanos.get(dealerIndex).add(System.nanoTime() - kittyT0);
        engine.setKitty(kitty);

        int tricks = 0;
        int invalidPlays = 0;

        // 出牌主循环（墩满自动结算，末墩结算后 phase 变为 ROUND_END 退出）
        int guard = 0;
        while (!engine.isRoundOver() && guard++ < 2000) {
            if (engine.getTrickCardsPlayed() == 4) {
                engine.evaluateTrick();
                tricks++;
                continue;
            }
            int seat = engine.getCurrentPlayerIndex();
            Player current = players[seat];

            long t0 = System.nanoTime();
            List<Card> play = strategies[seat].chooseCards(current, engine);
            decisionNanos.get(seat).add(System.nanoTime() - t0);

            if (play == null || play.isEmpty() || !engine.isValidPlay(seat, play)) {
                // AI 返回了非法出牌：计数并用 EasyAI 兜底，保证对局可继续
                invalidPlays++;
                play = fallback.chooseCards(current, engine);
            }

            updateTrackerBeforePlay(tracker, engine, seat, play);
            engine.playCards(seat, play);
            for (Card c : play) {
                tracker.cardPlayed(c, seat);
            }
        }

        RoundResult result = engine.calculateRoundResult();
        int winningTeam = result.getWinningTeam();
        return new RoundOutcome(winningTeam, result.isDeclarerWins(), engine.getDefenderPoints(),
            dealerIndex, trumpSuit, tricks, invalidPlays, decisionNanos);
    }

    private static AIStrategy createStrategy(AILevel level, CardTracker tracker, long seed,
                                             int hardIterations) {
        return switch (level) {
            case EASY -> new EasyAI();
            case MEDIUM -> new MediumAI(tracker);
            case HARD -> new HardAI(tracker, hardIterations, seed);
        };
    }

    /**
     * 镜像 {@code GameScreen.executePlayMulti} 的缺门判定：跟牌时若出的牌有效花色与领出花色不同，
     * 说明该玩家在领出花色上缺门，更新共享记牌器。
     */
    private static void updateTrackerBeforePlay(CardTracker tracker, GameEngine engine, int seat,
                                                List<Card> cards) {
        if (engine.getTrickCardsPlayed() <= 0) {
            return;
        }
        TrumpInfo trumpInfo = engine.getTrumpInfo();
        Card leadCard = engine.getCurrentTrick()[engine.getCurrentTrickLeader()];
        Suit leadSuit = trumpInfo.getEffectiveSuit(leadCard);
        if (leadSuit == null) {
            return;
        }
        for (Card card : cards) {
            if (trumpInfo.getEffectiveSuit(card) != leadSuit) {
                tracker.markVoidSuit(seat, leadSuit);
                break;
            }
        }
    }

    private static Suit mostCommonSuit(Player player) {
        Map<Suit, Integer> counts = new EnumMap<>(Suit.class);
        for (Card card : player.getHand()) {
            if (card.getSuit() != null) {
                counts.merge(card.getSuit(), 1, Integer::sum);
            }
        }
        Suit best = Suit.SPADE;
        int bestCount = -1;
        for (Map.Entry<Suit, Integer> e : counts.entrySet()) {
            if (e.getValue() > bestCount) {
                bestCount = e.getValue();
                best = e.getKey();
            }
        }
        return best;
    }
}

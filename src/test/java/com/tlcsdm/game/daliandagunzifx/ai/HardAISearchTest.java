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
import com.tlcsdm.game.daliandagunzifx.engine.TrumpInfo;
import com.tlcsdm.game.daliandagunzifx.model.Card;
import com.tlcsdm.game.daliandagunzifx.model.Suit;
import com.tlcsdm.game.daliandagunzifx.tracker.CardTracker;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * {@link HardAI} 的可复现搜索与迭代预算测试（对应审计 AI-02、AI-09 与 TEST-04）。
 * <p>
 * 原搜索以墙钟时间为唯一上限、用 {@code ThreadLocalRandom}，导致：快慢机器搜索深度不同、
 * 结果不可复现、无法做性能/质量回归。升级后以<strong>迭代数为主控、墙钟兜底</strong>，
 * 并注入种子，使搜索在固定预算下完全可复现。
 */
class HardAISearchTest {

    private GameEngine seededReadyEngine(long seed) {
        Player[] players = new Player[]{
            new Player(0, "P0", false),
            new Player(1, "P1", false),
            new Player(2, "P2", false),
            new Player(3, "P3", false)
        };
        GameEngine engine = new GameEngine(players);
        engine.startNewRound(new Random(seed));
        engine.declareTrump(0, Suit.SPADE);
        List<Card> kitty = new EasyAI().chooseKittyCards(players[0], engine.getKitty(),
            engine.getTrumpInfo());
        engine.setKitty(kitty);
        return engine;
    }

    @Test
    void testSeededSearchIsReproducibleAndExercised() {
        // 驱动两整局（各用全新但同种子/同预算的 HardAI 走四座），比较逐步出牌序列是否完全一致。
        // 可复现模式下搜索严格跑满迭代预算、不受墙钟影响，故与机器速度无关。
        // 同时累计整局实际完成的搜索迭代数，确保确实进入了 ISMCTS（而非全走启发式短路）。
        GamePlayLog log1 = playSeededGame(new HardAI(new CardTracker(), 60, 2026L), 13579L);
        GamePlayLog log2 = playSeededGame(new HardAI(new CardTracker(), 60, 2026L), 13579L);

        assertEquals(log1.plays, log2.plays, "相同种子 + 相同迭代预算：整局出牌序列应完全一致");
        assertTrue(log1.totalSearchIterations > 0,
            "整局中应真正触发 ISMCTS 搜索（累计完成迭代数>0），而非全部走启发式短路");
        assertEquals(log1.totalSearchIterations, log2.totalSearchIterations,
            "相同种子应得到相同的累计搜索迭代数");
    }

    @Test
    void testSearchRespectsIterationBudget() {
        int budget = 40;
        HardAI ai = new HardAI(new CardTracker(), budget, 24680L);
        GamePlayLog log = playSeededGame(ai, 97531L, budget);

        assertTrue(log.roundCompleted, "对局应正常完赛");
        assertTrue(log.maxSearchIterations > 0, "整局中应至少触发一次 ISMCTS 搜索（迭代数>0）");
        assertTrue(log.maxSearchIterations <= budget,
            "单次搜索完成迭代数应受预算约束: " + log.maxSearchIterations + " > " + budget);
    }

    /** 一整局自对弈的出牌记录与搜索统计。 */
    private static final class GamePlayLog {
        final List<List<Card>> plays = new ArrayList<>();
        long totalSearchIterations;
        int maxSearchIterations;
        boolean roundCompleted;
    }

    private GamePlayLog playSeededGame(HardAI ai, long seed) {
        return playSeededGame(ai, seed, Integer.MAX_VALUE);
    }

    /**
     * 用同一个 HardAI 驱动一整局（四座皆由其决策），记录逐步出牌与搜索迭代统计。
     * 每次决策后校验完成迭代数不超过 {@code budget}。
     */
    private GamePlayLog playSeededGame(HardAI ai, long seed, int budget) {
        CardTracker tracker = ai.getCardTracker();
        GameEngine engine = seededReadyEngine(seed);
        GamePlayLog log = new GamePlayLog();

        int guard = 0;
        while (!engine.isRoundOver() && guard++ < 2000) {
            if (engine.getTrickCardsPlayed() == 4) {
                engine.evaluateTrick();
                continue;
            }
            int seat = engine.getCurrentPlayerIndex();
            Player p = engine.getPlayers()[seat];
            List<Card> play = ai.chooseCards(p, engine);
            int iters = ai.getLastSearchIterations();
            assertTrue(iters <= budget, "完成迭代数不应超过预算: " + iters + " > " + budget);
            assertTrue(ai.getLastSearchExceptions() >= 0);
            log.totalSearchIterations += iters;
            log.maxSearchIterations = Math.max(log.maxSearchIterations, iters);
            log.plays.add(List.copyOf(play));

            markVoidIfNeeded(tracker, engine, seat, play);
            engine.playCards(seat, play);
            for (Card c : play) {
                tracker.cardPlayed(c, seat);
            }
        }
        log.roundCompleted = engine.isRoundOver();
        return log;
    }

    private void markVoidIfNeeded(CardTracker tracker, GameEngine engine, int seat, List<Card> cards) {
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
}

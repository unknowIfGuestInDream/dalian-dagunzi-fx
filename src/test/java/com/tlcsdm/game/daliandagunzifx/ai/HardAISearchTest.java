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

import com.tlcsdm.game.daliandagunzifx.engine.GameEngine;
import com.tlcsdm.game.daliandagunzifx.engine.Player;
import com.tlcsdm.game.daliandagunzifx.engine.TrumpInfo;
import com.tlcsdm.game.daliandagunzifx.model.Card;
import com.tlcsdm.game.daliandagunzifx.model.Suit;
import com.tlcsdm.game.daliandagunzifx.tracker.CardTracker;
import org.junit.jupiter.api.Test;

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
    void testSeededHardAIDecisionIsReproducible() {
        GameEngine engine = seededReadyEngine(13579L);
        Player current = engine.getPlayers()[engine.getCurrentPlayerIndex()];

        // chooseCards 不修改引擎（见 HardAITest.testHardAIDoesNotModifyOriginalEngine），
        // 故两个同种子、同预算的 HardAI 在同一引擎状态下必然做出一致决策。
        // 预算取较小值，确保「迭代数」而非墙钟成为绑定约束，结果与机器速度无关。
        HardAI a = new HardAI(new CardTracker(), 60, 2026L);
        HardAI b = new HardAI(new CardTracker(), 60, 2026L);

        List<Card> ra = a.chooseCards(current, engine);
        List<Card> rb = b.chooseCards(current, engine);

        assertEquals(ra, rb, "相同种子 + 相同迭代预算应得到完全一致的决策");
        assertEquals(a.getLastSearchIterations(), b.getLastSearchIterations(),
            "相同种子应得到相同的搜索迭代数");
    }

    @Test
    void testSearchRespectsIterationBudget() {
        int budget = 40;
        HardAI ai = new HardAI(new CardTracker(), budget, 24680L);
        CardTracker tracker = ai.getCardTracker();

        GameEngine engine = seededReadyEngine(97531L);
        int maxIterationsSeen = 0;

        // 用同一个 HardAI 驱动一整局（四座皆由其决策），逐步出牌并更新共享记牌器，
        // 保证触发 ISMCTS，并在每次决策后校验迭代数不超预算。
        int guard = 0;
        while (!engine.isRoundOver() && guard++ < 2000) {
            if (engine.getTrickCardsPlayed() == 4) {
                engine.evaluateTrick();
                continue;
            }
            int seat = engine.getCurrentPlayerIndex();
            Player p = engine.getPlayers()[seat];
            List<Card> play = ai.chooseCards(p, engine);
            maxIterationsSeen = Math.max(maxIterationsSeen, ai.getLastSearchIterations());
            assertTrue(ai.getLastSearchIterations() <= budget,
                "搜索迭代数不应超过预算: " + ai.getLastSearchIterations() + " > " + budget);
            assertTrue(ai.getLastSearchExceptions() >= 0);

            markVoidIfNeeded(tracker, engine, seat, play);
            engine.playCards(seat, play);
            for (Card c : play) {
                tracker.cardPlayed(c, seat);
            }
        }

        assertTrue(engine.isRoundOver(), "对局应正常完赛");
        assertTrue(maxIterationsSeen > 0, "整局中应至少触发一次 ISMCTS 搜索（迭代数>0）");
        assertTrue(maxIterationsSeen <= budget, "最大迭代数应受预算约束");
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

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
import com.tlcsdm.game.daliandagunzifx.model.PlayType;
import com.tlcsdm.game.daliandagunzifx.model.Rank;
import com.tlcsdm.game.daliandagunzifx.model.Suit;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class EasyAITest {

    @Test
    void testChooseCardReturnsValidCard() {
        Player[] players = new Player[]{
            new Player(0, "P0", false),
            new Player(1, "P1", false),
            new Player(2, "P2", false),
            new Player(3, "P3", false)
        };
        GameEngine engine = new GameEngine(players);
        engine.startNewRound();
        engine.declareTrump(0, Suit.SPADE);
        List<Card> kittyCards = players[0].getHand().stream()
            .filter(c -> c.getRank() != Rank.SMALL_JOKER && c.getRank() != Rank.BIG_JOKER)
            .limit(6)
            .toList();
        engine.setKitty(kittyCards);

        EasyAI ai = new EasyAI();
        Player currentPlayer = players[engine.getCurrentPlayerIndex()];
        Card chosen = ai.chooseCard(currentPlayer, engine);

        assertNotNull(chosen);
        assertTrue(currentPlayer.getHand().contains(chosen));
        assertTrue(engine.isValidPlay(currentPlayer.getId(), chosen));
    }

    @Test
    void testLeadAvoidsPointCards() {
        Player[] players = new Player[]{
            new Player(0, "P0", false),
            new Player(1, "P1", false),
            new Player(2, "P2", false),
            new Player(3, "P3", false)
        };
        GameEngine engine = new GameEngine(players);
        engine.startNewRound();
        engine.declareTrump(0, Suit.HEART);
        List<Card> kittyCards = players[0].getHand().stream()
            .filter(c -> c.getRank() != Rank.SMALL_JOKER && c.getRank() != Rank.BIG_JOKER)
            .limit(6)
            .toList();
        engine.setKitty(kittyCards);

        Player leader = players[engine.getCurrentPlayerIndex()];
        leader.getHand().clear();
        // Give the player only 10, 5, and Q of spades - non-trump cards
        Card spade10 = new Card(Suit.SPADE, Rank.TEN, 800);
        Card spade5 = new Card(Suit.SPADE, Rank.FIVE, 801);
        Card spadeQ = new Card(Suit.SPADE, Rank.QUEEN, 802);
        leader.addCards(List.of(spade10, spade5, spadeQ));

        EasyAI ai = new EasyAI();
        Card chosen = ai.chooseCard(leader, engine);

        // AI should lead with Q (non-point) instead of 10 or 5 (point cards)
        assertEquals(Rank.QUEEN, chosen.getRank(),
            "AI should avoid leading with point cards (10, 5) when non-point cards are available");
    }

    @Test
    void testLeadWithBangWhenAvailable() {
        Player[] players = new Player[]{
            new Player(0, "P0", false),
            new Player(1, "P1", false),
            new Player(2, "P2", false),
            new Player(3, "P3", false)
        };
        GameEngine engine = new GameEngine(players);
        engine.startNewRound();
        engine.declareTrump(0, Suit.HEART);
        List<Card> kittyCards = players[0].getHand().stream()
            .filter(c -> c.getRank() != Rank.SMALL_JOKER && c.getRank() != Rank.BIG_JOKER)
            .limit(6)
            .toList();
        engine.setKitty(kittyCards);

        Player leader = players[engine.getCurrentPlayerIndex()];
        leader.getHand().clear();
        // 给定两张相同花色点数的A牌（构成强副牌棒子）+ 一张单牌
        Card spadeA1 = new Card(Suit.SPADE, Rank.ACE, 800);
        Card spadeA2 = new Card(Suit.SPADE, Rank.ACE, 801);
        Card spadeQ = new Card(Suit.SPADE, Rank.QUEEN, 802);
        leader.addCards(List.of(spadeA1, spadeA2, spadeQ));

        EasyAI ai = new EasyAI();
        List<Card> chosen = ai.chooseCards(leader, engine);

        // AI应该主动出棒子（对子）
        assertEquals(2, chosen.size(), "AI应主动出对子(棒子)");
        PlayType playType = engine.determinePlayType(chosen);
        assertEquals(PlayType.BANG, playType, "出的牌应该是棒子(BANG)类型");
    }

    @Test
    void testLeadWithGunziWhenAvailable() {
        Player[] players = new Player[]{
            new Player(0, "P0", false),
            new Player(1, "P1", false),
            new Player(2, "P2", false),
            new Player(3, "P3", false)
        };
        GameEngine engine = new GameEngine(players);
        engine.startNewRound();
        engine.declareTrump(0, Suit.HEART);
        List<Card> kittyCards = players[0].getHand().stream()
            .filter(c -> c.getRank() != Rank.SMALL_JOKER && c.getRank() != Rank.BIG_JOKER)
            .limit(6)
            .toList();
        engine.setKitty(kittyCards);

        Player leader = players[engine.getCurrentPlayerIndex()];
        leader.getHand().clear();
        // 给定三张相同花色点数的A牌（构成强副牌滚子）+ 一张单牌
        Card spadeA1 = new Card(Suit.SPADE, Rank.ACE, 800);
        Card spadeA2 = new Card(Suit.SPADE, Rank.ACE, 801);
        Card spadeA3 = new Card(Suit.SPADE, Rank.ACE, 803);
        Card spadeQ = new Card(Suit.SPADE, Rank.QUEEN, 802);
        leader.addCards(List.of(spadeA1, spadeA2, spadeA3, spadeQ));

        EasyAI ai = new EasyAI();
        List<Card> chosen = ai.chooseCards(leader, engine);

        // AI应该主动出滚子
        assertEquals(3, chosen.size(), "AI应主动出滚子");
        PlayType playType = engine.determinePlayType(chosen);
        assertEquals(PlayType.GUNZI, playType, "出的牌应该是滚子(GUNZI)类型");
    }

    @Test
    void testLeadAvoidsKingPointCard() {
        Player[] players = new Player[]{
            new Player(0, "P0", false),
            new Player(1, "P1", false),
            new Player(2, "P2", false),
            new Player(3, "P3", false)
        };
        GameEngine engine = new GameEngine(players);
        engine.startNewRound();
        engine.declareTrump(0, Suit.HEART);
        List<Card> kittyCards = players[0].getHand().stream()
            .filter(c -> c.getRank() != Rank.SMALL_JOKER && c.getRank() != Rank.BIG_JOKER)
            .limit(6)
            .toList();
        engine.setKitty(kittyCards);

        Player leader = players[engine.getCurrentPlayerIndex()];
        leader.getHand().clear();
        // K(分牌) 和 J(非分牌)
        Card spadeK = new Card(Suit.SPADE, Rank.KING, 800);
        Card spadeJ = new Card(Suit.SPADE, Rank.JACK, 801);
        leader.addCards(List.of(spadeK, spadeJ));

        EasyAI ai = new EasyAI();
        Card chosen = ai.chooseCard(leader, engine);

        // AI不应该主动出K（分牌），应该出J
        assertEquals(Rank.JACK, chosen.getRank(),
            "AI不应该主动出K(分牌)，应该选非分牌J");
    }

    @Test
    void testPlayPointsForPartnerPrefersHighestPoints() {
        EasyAI ai = new EasyAI();
        com.tlcsdm.game.daliandagunzifx.engine.TrumpInfo trumpInfo =
            new com.tlcsdm.game.daliandagunzifx.engine.TrumpInfo(Suit.HEART, Rank.THREE);

        // K(10分), 10(10分), 5(5分), J(0分)
        Card spadeK = new Card(Suit.SPADE, Rank.KING, 800);
        Card spade10 = new Card(Suit.SPADE, Rank.TEN, 801);
        Card spade5 = new Card(Suit.SPADE, Rank.FIVE, 802);
        Card spadeJ = new Card(Suit.SPADE, Rank.JACK, 803);

        // 有分牌时，应该返回分值最高的牌（K或10，都是10分）
        Card chosen = ai.playPointsForPartner(List.of(spadeJ, spade5, spade10, spadeK), trumpInfo);
        assertTrue(chosen.getPoints() == 10,
            "队友赢时应优先出分值最高的牌(K/10=10分)，实际出了: " + chosen.getRank());

        // 只有非分牌时，应该返回最小的牌
        Card chosenNoPoints = ai.playPointsForPartner(List.of(spadeJ,
            new Card(Suit.SPADE, Rank.QUEEN, 804)), trumpInfo);
        assertEquals(Rank.JACK, chosenNoPoints.getRank(),
            "无分牌时应出最小的牌");
    }

    @Test
    void testVoidInSuitPrefersNonTrump() {
        // Bug 1: 缺门时应垫非主牌，不应出高价值主牌
        Player[] players = new Player[]{
            new Player(0, "P0", false),
            new Player(1, "P1", false),
            new Player(2, "P2", false),
            new Player(3, "P3", false)
        };
        GameEngine engine = new GameEngine(players);
        engine.startNewRound();
        engine.declareTrump(0, Suit.HEART);
        List<Card> kittyCards = players[0].getHand().stream()
            .filter(c -> c.getRank() != Rank.SMALL_JOKER && c.getRank() != Rank.BIG_JOKER)
            .limit(6)
            .toList();
        engine.setKitty(kittyCards);

        // Player 0 leads with ♠A
        players[0].getHand().clear();
        Card spadeA = new Card(Suit.SPADE, Rank.ACE, 900);
        players[0].addCards(List.of(spadeA));
        engine.playCard(0, spadeA);

        // Player 1 has NO spades, but has clubs (non-trump) and some trumps
        players[1].getHand().clear();
        Card club4 = new Card(Suit.CLUB, Rank.FOUR, 901);
        Card club7 = new Card(Suit.CLUB, Rank.SEVEN, 902);
        Card heart10 = new Card(Suit.HEART, Rank.TEN, 903);  // 主牌10
        Card smallJoker = new Card(null, Rank.SMALL_JOKER, 904); // 小王
        players[1].addCards(List.of(club4, club7, heart10, smallJoker));

        EasyAI ai = new EasyAI();
        Card chosen = ai.chooseCard(players[1], engine);

        // AI应该出非主牌(club4或club7)，不应浪费主牌10或小王
        assertFalse(engine.getTrumpInfo().isTrump(chosen),
            "缺门时有非主牌可垫，不应出主牌。实际出了: " + chosen.getRank() + " " + chosen.getSuit());
    }

    @Test
    void testFollowTrumpSinglePreservesDiamondTwo() {
        // 方片是主时，跟主牌不应用♦2赢低分墩（♦2是大牌，应保留）
        Player[] players = new Player[]{
            new Player(0, "P0", false),
            new Player(1, "P1", false),
            new Player(2, "P2", false),
            new Player(3, "P3", false)
        };
        GameEngine engine = new GameEngine(players);
        engine.startNewRound();
        // 方片是主，打3级（默认级牌THREE）
        engine.declareTrump(0, Suit.DIAMOND);
        List<Card> kittyCards = players[0].getHand().stream()
            .filter(c -> c.getRank() != Rank.SMALL_JOKER && c.getRank() != Rank.BIG_JOKER)
            .limit(6)
            .toList();
        engine.setKitty(kittyCards);

        // Player 0 leads with ♦10（主牌，10分）
        players[0].getHand().clear();
        Card diamond10 = new Card(Suit.DIAMOND, Rank.TEN, 920);
        players[0].addCards(List.of(diamond10));
        engine.playCard(0, diamond10);

        // Player 1 has ♦2（特殊主牌）、♦4、♦7
        // ♦4(904) 和 ♦7(907) 都打不过 ♦10(910)，只有 ♦2(996) 能赢
        // 但 ♦2 是大牌，不应该为了10分就打出去
        players[1].getHand().clear();
        Card diamond2 = new Card(Suit.DIAMOND, Rank.TWO, 921);
        Card diamond4 = new Card(Suit.DIAMOND, Rank.FOUR, 922);
        Card diamond7 = new Card(Suit.DIAMOND, Rank.SEVEN, 923);
        players[1].addCards(List.of(diamond2, diamond4, diamond7));

        EasyAI ai = new EasyAI();
        Card chosen = ai.chooseCard(players[1], engine);

        // 应出♦4（最小的非特殊主牌），而不是♦2
        assertFalse(ai.isSpecialTrump(chosen, engine.getTrumpInfo()),
            "跟主牌时有非特殊主牌可出，不应出♦2等特殊主牌。实际出了: " + chosen.getRank() + " " + chosen.getSuit());
        assertEquals(Rank.FOUR, chosen.getRank(),
            "应出方片4（最小的非特殊主牌），比如再打3，方片4是最小牌");
    }

    @Test
    void testFollowTrumpBangPlaysSmallTrumps() {
        // Bug 2: 跟主牌棒子时应出小主牌，不应出2/王等特殊主牌
        Player[] players = new Player[]{
            new Player(0, "P0", false),
            new Player(1, "P1", false),
            new Player(2, "P2", false),
            new Player(3, "P3", false)
        };
        GameEngine engine = new GameEngine(players);
        engine.startNewRound();
        engine.declareTrump(0, Suit.HEART);
        List<Card> kittyCards = players[0].getHand().stream()
            .filter(c -> c.getRank() != Rank.SMALL_JOKER && c.getRank() != Rank.BIG_JOKER)
            .limit(6)
            .toList();
        engine.setKitty(kittyCards);

        // Player 0 leads with trump BANG (two ♥4)
        players[0].getHand().clear();
        Card heart4a = new Card(Suit.HEART, Rank.FOUR, 910);
        Card heart4b = new Card(Suit.HEART, Rank.FOUR, 911);
        players[0].addCards(List.of(heart4a, heart4b));
        engine.playCards(0, List.of(heart4a, heart4b));

        // Player 1 has a mix of small heart trumps and special trumps
        players[1].getHand().clear();
        Card heart6 = new Card(Suit.HEART, Rank.SIX, 912);
        Card heart8 = new Card(Suit.HEART, Rank.EIGHT, 913);
        Card twoClub = new Card(Suit.CLUB, Rank.TWO, 914);  // 特殊主牌 2
        Card smallJoker = new Card(null, Rank.SMALL_JOKER, 915); // 特殊主牌 小王
        players[1].addCards(List.of(heart6, heart8, twoClub, smallJoker));

        EasyAI ai = new EasyAI();
        List<Card> chosen = ai.chooseCards(players[1], engine);

        assertEquals(2, chosen.size(), "应该出2张牌");
        // 应该出小主牌(heart6, heart8)，不应出2或小王
        for (Card card : chosen) {
            assertFalse(ai.isSpecialTrump(card, engine.getTrumpInfo()),
                "跟主牌棒子有非特殊主牌时，不应出特殊主牌(2/王等)。实际出了: " + card.getRank());
        }
    }

    @Test
    void testChooseKittyCardsKeepsAces() {
        // 庄家扣底牌时不应把A扣下去，A是最大的非主牌
        Player[] players = new Player[]{
            new Player(0, "P0", false),
            new Player(1, "P1", false),
            new Player(2, "P2", false),
            new Player(3, "P3", false)
        };
        GameEngine engine = new GameEngine(players);
        engine.startNewRound();
        engine.declareTrump(0, Suit.HEART);

        // 手动设置手牌：包含A和低牌
        players[0].getHand().clear();
        Card spadeA = new Card(Suit.SPADE, Rank.ACE, 800);
        Card clubA = new Card(Suit.CLUB, Rank.ACE, 801);
        Card spade4 = new Card(Suit.SPADE, Rank.FOUR, 802);
        Card spade6 = new Card(Suit.SPADE, Rank.SIX, 803);
        Card club7 = new Card(Suit.CLUB, Rank.SEVEN, 804);
        Card club8 = new Card(Suit.CLUB, Rank.EIGHT, 805);
        Card diamond4 = new Card(Suit.DIAMOND, Rank.FOUR, 806);
        Card diamond6 = new Card(Suit.DIAMOND, Rank.SIX, 807);
        Card diamond9 = new Card(Suit.DIAMOND, Rank.NINE, 808);
        Card heart4 = new Card(Suit.HEART, Rank.FOUR, 809);
        players[0].addCards(List.of(spadeA, clubA, spade4, spade6, club7, club8,
            diamond4, diamond6, diamond9, heart4));

        var trumpInfo = engine.getTrumpInfo();
        EasyAI ai = new EasyAI();
        List<Card> kitty = ai.chooseKittyCards(players[0], List.of(), trumpInfo);

        assertEquals(6, kitty.size(), "应该扣6张牌");
        // A不应在扣的牌中
        for (Card card : kitty) {
            assertNotEquals(Rank.ACE, card.getRank(),
                "A是最大的非主牌，不应被扣进底牌。实际扣了: " + card.getDisplayName());
        }
    }

    @Test
    void testChooseKittyCardsKouWangWhenTrumpStrong() {
        // 庄家扣牌时允许考虑扣王：仅当主牌极强且仍握大王（扣小王后仍绝对控场）时，才扣小王搏升级。
        TrumpInfo trumpInfo = new TrumpInfo(Suit.SPADE, Rank.THREE);
        Player dealer = new Player(0, "P0", false);

        int id = 0;
        // 保留大王（顶级控制牌，且满足"持大王才扣小王"的前提）
        dealer.addCards(List.of(new Card(null, Rank.BIG_JOKER, id++)));
        // 待扣的小王
        Card smallJoker = new Card(null, Rank.SMALL_JOKER, id++);
        dealer.addCards(List.of(smallJoker));
        // 4 张常主 2（各花色均为主牌，均为顶级控制牌）→ topTrump = 大王+小王+4×2 = 6
        dealer.addCards(List.of(
            new Card(Suit.SPADE, Rank.TWO, id++),
            new Card(Suit.HEART, Rank.TWO, id++),
            new Card(Suit.CLUB, Rank.TWO, id++),
            new Card(Suit.DIAMOND, Rank.TWO, id++)));
        // 13 张普通黑桃主牌（跳过 3 级牌，三副牌允许重复）→ 主牌总数 = 大王1+4×2+13 = 18
        Rank[] plainSpades = {Rank.FOUR, Rank.FIVE, Rank.SIX, Rank.SEVEN, Rank.EIGHT,
            Rank.NINE, Rank.TEN, Rank.JACK, Rank.QUEEN, Rank.KING, Rank.ACE,
            Rank.FOUR, Rank.FIVE};
        for (Rank rank : plainSpades) {
            dealer.addCards(List.of(new Card(Suit.SPADE, rank, id++)));
        }
        // 5 张低的非主牌，供扣底填充（避免扣掉重要主牌）
        dealer.addCards(List.of(
            new Card(Suit.HEART, Rank.FOUR, id++),
            new Card(Suit.HEART, Rank.FIVE, id++),
            new Card(Suit.HEART, Rank.SIX, id++),
            new Card(Suit.HEART, Rank.SEVEN, id++),
            new Card(Suit.HEART, Rank.EIGHT, id++)));

        EasyAI ai = new EasyAI();
        List<Card> kitty = ai.chooseKittyCards(dealer, List.of(), trumpInfo);

        assertEquals(6, kitty.size(), "应该扣6张牌");
        assertTrue(kitty.stream().anyMatch(c -> c.getRank() == Rank.SMALL_JOKER),
            "主牌极强且持大王时应考虑扣小王（扣王）");
        assertTrue(kitty.stream().noneMatch(c -> c.getRank() == Rank.BIG_JOKER),
            "大王价值过高，不应主动扣");
    }

    @Test
    void testChooseKittyCardsNoKouWangWithoutBigJoker() {
        // item 1：主牌虽多，但手中无大王时不应扣王——扣掉小王将丢失最高控制牌。
        // 这正是修复前"无论手牌如何都爱扣王"的典型场景。
        TrumpInfo trumpInfo = new TrumpInfo(Suit.SPADE, Rank.THREE);
        Player dealer = new Player(0, "P0", false);

        int id = 0;
        // 18 张黑桃主牌（无大王），主牌数量足够但缺最高控制牌
        for (int i = 0; i < 18; i++) {
            Rank rank = Rank.values()[4 + (i % 8)]; // 跳过 3（主牌级）
            dealer.addCards(List.of(new Card(Suit.SPADE, rank, id++)));
        }
        dealer.addCards(List.of(new Card(null, Rank.SMALL_JOKER, id++)));
        dealer.addCards(List.of(
            new Card(Suit.HEART, Rank.FOUR, id++),
            new Card(Suit.HEART, Rank.FIVE, id++),
            new Card(Suit.HEART, Rank.SIX, id++),
            new Card(Suit.HEART, Rank.SEVEN, id++),
            new Card(Suit.HEART, Rank.EIGHT, id++),
            new Card(Suit.HEART, Rank.NINE, id++)));

        EasyAI ai = new EasyAI();
        List<Card> kitty = ai.chooseKittyCards(dealer, List.of(), trumpInfo);

        assertEquals(6, kitty.size(), "应该扣6张牌");
        assertTrue(kitty.stream().noneMatch(c -> c.getRank() == Rank.SMALL_JOKER),
            "手中无大王时扣小王会丢失最高控制牌，不应扣王");
    }

    @Test
    void testChooseKittyCardsNoKouWangWhenTrumpWeak() {
        // 主牌不强时不应扣王，避免无谓的升级冒险
        TrumpInfo trumpInfo = new TrumpInfo(Suit.SPADE, Rank.THREE);
        Player dealer = new Player(0, "P0", false);

        int id = 0;
        dealer.addCards(List.of(
            new Card(Suit.SPADE, Rank.FOUR, id++),
            new Card(Suit.SPADE, Rank.FIVE, id++)));
        dealer.addCards(List.of(new Card(null, Rank.SMALL_JOKER, id++)));
        for (int i = 0; i < 8; i++) {
            Rank rank = Rank.values()[4 + (i % 8)];
            dealer.addCards(List.of(new Card(Suit.HEART, rank, id++)));
        }

        EasyAI ai = new EasyAI();
        List<Card> kitty = ai.chooseKittyCards(dealer, List.of(), trumpInfo);

        assertEquals(6, kitty.size(), "应该扣6张牌");
        assertTrue(kitty.stream().noneMatch(c -> c.getRank() == Rank.SMALL_JOKER),
            "主牌不强时不应扣王");
    }

    @Test
    void testPlayLowProtectsSpecialTrumps() {
        // playLow应该优先出非特殊主牌的小牌
        var trumpInfo = new TrumpInfo(Suit.HEART, Rank.THREE);
        EasyAI ai = new EasyAI();

        Card heart4 = new Card(Suit.HEART, Rank.FOUR, 900);
        Card heart6 = new Card(Suit.HEART, Rank.SIX, 901);
        Card heart2 = new Card(Suit.HEART, Rank.TWO, 902);
        Card smallJoker = new Card(null, Rank.SMALL_JOKER, 903);

        // 有非特殊主牌时，应出非特殊的最小牌
        Card result = ai.playLow(List.of(heart4, heart6, heart2, smallJoker), trumpInfo);
        assertEquals(heart4, result,
            "有非特殊主牌(♥4, ♥6)时，应出♥4而不是特殊主牌(♥2/小王)。实际出了: " + result.getDisplayName());

        // 只有特殊主牌时，出最小的特殊主牌
        Card result2 = ai.playLow(List.of(heart2, smallJoker), trumpInfo);
        assertEquals(heart2, result2,
            "只有特殊主牌时，应出最小的(♥2)。实际出了: " + result2.getDisplayName());
    }

    @Test
    void testPartnerFollowPlaysLowWhenPartnerWinning() {
        // Issue 2: 队友出A时，我方跟牌应出最小牌，不应跟着出A
        Player[] players = new Player[]{
            new Player(0, "P0", true),
            new Player(1, "P1", false),
            new Player(2, "P2", false),
            new Player(3, "P3", false)
        };
        GameEngine engine = new GameEngine(players);
        engine.startNewRound();
        engine.declareTrump(0, Suit.HEART);
        List<Card> kittyCards = players[0].getHand().stream()
            .filter(c -> c.getRank() != Rank.SMALL_JOKER && c.getRank() != Rank.BIG_JOKER)
            .limit(6)
            .toList();
        engine.setKitty(kittyCards);

        // Player 0 leads with ♠A
        players[0].getHand().clear();
        Card spadeA = new Card(Suit.SPADE, Rank.ACE, 900);
        players[0].addCards(List.of(spadeA));
        engine.playCard(0, spadeA);

        // Player 1 follows with ♠8
        players[1].getHand().clear();
        Card spade8 = new Card(Suit.SPADE, Rank.EIGHT, 901);
        players[1].addCards(List.of(spade8));
        engine.playCard(1, spade8);

        // Player 2 (搭档) has ♠A, ♠4, ♠6 - should play smallest(♠4), not A
        // 注意：trumpRank默认THREE，♠3是主牌，所以用♠4和♠6
        players[2].getHand().clear();
        Card spadeA2 = new Card(Suit.SPADE, Rank.ACE, 902);
        Card spade4 = new Card(Suit.SPADE, Rank.FOUR, 903);
        Card spade6 = new Card(Suit.SPADE, Rank.SIX, 904);
        players[2].addCards(List.of(spadeA2, spade4, spade6));

        EasyAI ai = new EasyAI();
        Card chosen = ai.chooseCard(players[2], engine);

        // 队友(P0)已出A且赢着，P2应出最小的牌(♠4)，不应出A
        assertNotEquals(Rank.ACE, chosen.getRank(),
            "队友已出A且赢着时，不应跟出A，应出小牌。实际出了: " + chosen.getDisplayName());
        assertEquals(Rank.FOUR, chosen.getRank(),
            "应出最小的非分牌(♠4)。实际出了: " + chosen.getDisplayName());
    }

    @Test
    void testOpponentAvoidsDumpingPointsWhenCantWin() {
        // Issue 4: 对手无法赢墩时不应出K等分牌
        Player[] players = new Player[]{
            new Player(0, "P0", true),
            new Player(1, "P1", false),
            new Player(2, "P2", false),
            new Player(3, "P3", false)
        };
        GameEngine engine = new GameEngine(players);
        engine.startNewRound();
        engine.declareTrump(0, Suit.HEART);
        List<Card> kittyCards = players[0].getHand().stream()
            .filter(c -> c.getRank() != Rank.SMALL_JOKER && c.getRank() != Rank.BIG_JOKER)
            .limit(6)
            .toList();
        engine.setKitty(kittyCards);

        // Player 0 leads with ♠A
        players[0].getHand().clear();
        Card spadeA = new Card(Suit.SPADE, Rank.ACE, 900);
        players[0].addCards(List.of(spadeA));
        engine.playCard(0, spadeA);

        // Player 1 (对手) has ♠K, ♠8, ♠4 - should play smallest non-point, not K
        players[1].getHand().clear();
        Card spadeK = new Card(Suit.SPADE, Rank.KING, 901);
        Card spade8 = new Card(Suit.SPADE, Rank.EIGHT, 902);
        Card spade4 = new Card(Suit.SPADE, Rank.FOUR, 903);
        players[1].addCards(List.of(spadeK, spade8, spade4));

        EasyAI ai = new EasyAI();
        Card chosen = ai.chooseCard(players[1], engine);

        // 对手无法赢A，应出最小的非分牌，不应出K(10分)
        assertEquals(0, chosen.getPoints(),
            "无法赢墩时不应出分牌(K=10分)。实际出了: " + chosen.getDisplayName());
        assertEquals(Rank.FOUR, chosen.getRank(),
            "应出最小的非分牌(♠4)。实际出了: " + chosen.getDisplayName());
    }

    @Test
    void testMultiCardFollowPrefersNonTrumpWhenCantWin() {
        // Issue 3: 跟棒子时无法用主牌管上，应垫非主牌而非浪费主牌
        Player[] players = new Player[]{
            new Player(0, "P0", true),
            new Player(1, "P1", false),
            new Player(2, "P2", false),
            new Player(3, "P3", false)
        };
        GameEngine engine = new GameEngine(players);
        engine.startNewRound();
        engine.declareTrump(0, Suit.HEART);
        List<Card> kittyCards = players[0].getHand().stream()
            .filter(c -> c.getRank() != Rank.SMALL_JOKER && c.getRank() != Rank.BIG_JOKER)
            .limit(6)
            .toList();
        engine.setKitty(kittyCards);

        // Player 0 leads with ♠A棒子 (2张♠A)
        players[0].getHand().clear();
        Card spadeA1 = new Card(Suit.SPADE, Rank.ACE, 900);
        Card spadeA2 = new Card(Suit.SPADE, Rank.ACE, 901);
        players[0].addCards(List.of(spadeA1, spadeA2));
        engine.playCards(0, List.of(spadeA1, spadeA2));

        // Player 1 has NO spades, has clubs (non-trump) and individual trump cards (not a pair)
        players[1].getHand().clear();
        Card club4 = new Card(Suit.CLUB, Rank.FOUR, 910);
        Card club7 = new Card(Suit.CLUB, Rank.SEVEN, 911);
        Card heart5 = new Card(Suit.HEART, Rank.FIVE, 912);  // 主牌5
        Card heart8 = new Card(Suit.HEART, Rank.EIGHT, 913);  // 主牌8
        players[1].addCards(List.of(club4, club7, heart5, heart8));

        // 确保Player 2和3有足够的牌
        players[2].getHand().clear();
        players[2].addCards(List.of(
            new Card(Suit.DIAMOND, Rank.FOUR, 920),
            new Card(Suit.DIAMOND, Rank.SIX, 921)));
        players[3].getHand().clear();
        players[3].addCards(List.of(
            new Card(Suit.DIAMOND, Rank.SEVEN, 922),
            new Card(Suit.DIAMOND, Rank.EIGHT, 923)));

        EasyAI ai = new EasyAI();
        List<Card> chosen = ai.chooseCards(players[1], engine);

        assertEquals(2, chosen.size(), "应出2张牌跟棒子");

        // 没有能组成棒子管上A棒子的主牌，应优先垫非主牌
        TrumpInfo trumpInfo = engine.getTrumpInfo();
        for (Card card : chosen) {
            assertFalse(trumpInfo.isTrump(card),
                "无法用主牌管上时应垫非主牌，不应浪费主牌。实际出了: " + card.getDisplayName());
        }
    }

    @Test
    void testFollowSuitOnlyPointCardsShouldTryToWin() {
        // 对方赢时，若手中只有分牌可跟，应尝试赢墩而非白送分给对方
        Player[] players = new Player[]{
            new Player(0, "P0", true),
            new Player(1, "P1", false),
            new Player(2, "P2", false),
            new Player(3, "P3", false)
        };
        GameEngine engine = new GameEngine(players);
        engine.startNewRound();
        engine.declareTrump(0, Suit.HEART);
        List<Card> kittyCards = players[0].getHand().stream()
            .filter(c -> c.getRank() != Rank.SMALL_JOKER && c.getRank() != Rank.BIG_JOKER)
            .limit(6)
            .toList();
        engine.setKitty(kittyCards);

        // Player 0 (庄家) leads with ♠9（0分）
        players[0].getHand().clear();
        Card spade9 = new Card(Suit.SPADE, Rank.NINE, 900);
        players[0].addCards(List.of(spade9));
        engine.playCard(0, spade9);

        // Player 1 (闲家) has only point spades: ♠5(5分), ♠K(10分)
        // 对方(P0)赢着，手中只有分牌 → 应尝试用♠K赢墩
        players[1].getHand().clear();
        Card spade5 = new Card(Suit.SPADE, Rank.FIVE, 901);
        Card spadeK = new Card(Suit.SPADE, Rank.KING, 902);
        players[1].addCards(List.of(spade5, spadeK));

        // 确保其他玩家有牌
        players[2].getHand().clear();
        players[2].addCards(List.of(new Card(Suit.DIAMOND, Rank.FOUR, 910)));
        players[3].getHand().clear();
        players[3].addCards(List.of(new Card(Suit.DIAMOND, Rank.SIX, 911)));

        EasyAI ai = new EasyAI();
        Card chosen = ai.chooseCard(players[1], engine);

        // K♠能赢9♠，应出K♠赢墩，而非出5♠白给对方5分
        assertEquals(Rank.KING, chosen.getRank(),
            "只有分牌可跟且能赢时，应尝试赢墩而非白送分。实际出了: " + chosen.getDisplayName());
    }

    @Test
    void testNoSuitOnlyPointNonTrumpShouldUseTrumpToWin() {
        // 无花色可跟、非主牌全是分牌时，应用主牌赢墩避免送分
        Player[] players = new Player[]{
            new Player(0, "P0", true),
            new Player(1, "P1", false),
            new Player(2, "P2", false),
            new Player(3, "P3", false)
        };
        GameEngine engine = new GameEngine(players);
        engine.startNewRound();
        engine.declareTrump(0, Suit.HEART);
        List<Card> kittyCards = players[0].getHand().stream()
            .filter(c -> c.getRank() != Rank.SMALL_JOKER && c.getRank() != Rank.BIG_JOKER)
            .limit(6)
            .toList();
        engine.setKitty(kittyCards);

        // Player 0 leads with ♠9
        players[0].getHand().clear();
        Card spade9 = new Card(Suit.SPADE, Rank.NINE, 900);
        players[0].addCards(List.of(spade9));
        engine.playCard(0, spade9);

        // Player 1: 无♠可跟，非主牌只有分牌(♣5, ♦K)，有非特殊主牌(♥4)
        // 应用♥4(主牌)赢墩，而非垫♣5送分给对方
        players[1].getHand().clear();
        Card club5 = new Card(Suit.CLUB, Rank.FIVE, 901);
        Card diamondK = new Card(Suit.DIAMOND, Rank.KING, 902);
        Card heart4 = new Card(Suit.HEART, Rank.FOUR, 903);
        players[1].addCards(List.of(club5, diamondK, heart4));

        // 确保其他玩家有牌
        players[2].getHand().clear();
        players[2].addCards(List.of(new Card(Suit.DIAMOND, Rank.FOUR, 910)));
        players[3].getHand().clear();
        players[3].addCards(List.of(new Card(Suit.DIAMOND, Rank.SIX, 911)));

        EasyAI ai = new EasyAI();
        TrumpInfo trumpInfo = engine.getTrumpInfo();
        Card chosen = ai.chooseCard(players[1], engine);

        // 应出主牌赢墩，避免送分
        assertTrue(trumpInfo.isTrump(chosen),
            "非主牌全是分牌时，应用主牌赢墩而非送分给对方。实际出了: " + chosen.getDisplayName());
    }

    @Test
    void testLeadMultiDoesNotLeadKingBangInMidGame() {
        // K是分牌(10分)，开局/中局（手牌多）AI不应主动领出棒K，避免被对手主牌管上倒送20分
        Player[] players = new Player[]{
            new Player(0, "P0", false),
            new Player(1, "P1", false),
            new Player(2, "P2", false),
            new Player(3, "P3", false)
        };
        GameEngine engine = new GameEngine(players);
        engine.startNewRound(new java.util.Random(20260219L));
        engine.declareTrump(0, Suit.HEART);
        List<Card> kittyCards = players[0].getHand().stream()
            .filter(c -> c.getRank() != Rank.SMALL_JOKER && c.getRank() != Rank.BIG_JOKER)
            .limit(6)
            .toList();
        engine.setKitty(kittyCards);

        Player leader = players[engine.getCurrentPlayerIndex()];
        leader.getHand().clear();
        // 棒K + 一手其它非分副牌（总手牌数 > 残局阈值，模拟开局/中局）
        List<Card> hand = new java.util.ArrayList<>();
        hand.add(new Card(Suit.SPADE, Rank.KING, 800));
        hand.add(new Card(Suit.SPADE, Rank.KING, 801));
        hand.add(new Card(Suit.SPADE, Rank.SEVEN, 802));
        hand.add(new Card(Suit.CLUB, Rank.THREE, 803));
        hand.add(new Card(Suit.CLUB, Rank.FOUR, 804));
        hand.add(new Card(Suit.CLUB, Rank.SIX, 805));
        hand.add(new Card(Suit.CLUB, Rank.SEVEN, 806));
        hand.add(new Card(Suit.CLUB, Rank.EIGHT, 807));
        hand.add(new Card(Suit.CLUB, Rank.NINE, 808));
        hand.add(new Card(Suit.DIAMOND, Rank.THREE, 809));
        hand.add(new Card(Suit.DIAMOND, Rank.FOUR, 810));
        hand.add(new Card(Suit.DIAMOND, Rank.SIX, 811));
        leader.addCards(hand);
        assertTrue(leader.getHand().size() > EasyAI.SMALL_TRUMP_LEAD_MAX_HAND,
            "测试前置：手牌数应超过残局阈值以模拟中局");

        EasyAI ai = new EasyAI();
        List<Card> chosen = ai.chooseCards(leader, engine);

        // 中局不应主动出棒K（K是分牌10分，风险太大）
        if (chosen.size() == 2 && engine.determinePlayType(chosen) == PlayType.BANG) {
            for (Card c : chosen) {
                assertNotEquals(Rank.KING, c.getRank(),
                    "中局手牌多时 AI 不应主动领出棒K（K是分牌10分，易被对手主牌管上倒送分）");
            }
        }
    }

    @Test
    void testLeadMultiPlaysKingBangInEndgame() {
        // 残局（手牌少、对手主牌多半已出）：手里有棒K 应整组领出兑现，而不是拆成单张逐张出
        Player[] players = new Player[]{
            new Player(0, "P0", false),
            new Player(1, "P1", false),
            new Player(2, "P2", false),
            new Player(3, "P3", false)
        };
        GameEngine engine = new GameEngine(players);
        engine.startNewRound(new java.util.Random(20260219L));
        engine.declareTrump(0, Suit.HEART);
        List<Card> kittyCards = players[0].getHand().stream()
            .filter(c -> c.getRank() != Rank.SMALL_JOKER && c.getRank() != Rank.BIG_JOKER)
            .limit(6)
            .toList();
        engine.setKitty(kittyCards);

        Player leader = players[engine.getCurrentPlayerIndex()];
        leader.getHand().clear();
        // 残局手牌：棒K（黑桃K×2，不同副牌）+ 一张小单牌
        Card spadeK1 = new Card(Suit.SPADE, Rank.KING, 800);
        Card spadeK2 = new Card(Suit.SPADE, Rank.KING, 801);
        Card spade7 = new Card(Suit.SPADE, Rank.SEVEN, 802);
        leader.addCards(List.of(spadeK1, spadeK2, spade7));
        assertTrue(leader.getHand().size() <= EasyAI.SMALL_TRUMP_LEAD_MAX_HAND,
            "测试前置：手牌数应不超过残局阈值");

        EasyAI ai = new EasyAI();
        List<Card> chosen = ai.chooseCards(leader, engine);

        // 残局应主动整组出棒K（而非拆成单张），兑现这组几乎必赢的强牌
        assertEquals(2, chosen.size(), "残局 AI 应整组领出棒K");
        assertEquals(PlayType.BANG, engine.determinePlayType(chosen), "领出的应是棒子(BANG)类型");
        for (Card c : chosen) {
            assertEquals(Rank.KING, c.getRank(), "残局领出的棒子应为棒K");
        }
    }

    @Test
    void testMultiCardFillPreservesAce() {
        // 多牌跟牌时填充非花色牌，应保留A（A是最有价值的单牌）
        Player[] players = new Player[]{
            new Player(0, "P0", false),
            new Player(1, "P1", false),
            new Player(2, "P2", false),
            new Player(3, "P3", false)
        };
        GameEngine engine = new GameEngine(players);
        engine.startNewRound();
        engine.declareTrump(0, Suit.HEART);
        List<Card> kittyCards = players[0].getHand().stream()
            .filter(c -> c.getRank() != Rank.SMALL_JOKER && c.getRank() != Rank.BIG_JOKER)
            .limit(6)
            .toList();
        engine.setKitty(kittyCards);

        // Player 0 leads with spade BANG
        players[0].getHand().clear();
        Card spade9a = new Card(Suit.SPADE, Rank.NINE, 800);
        Card spade9b = new Card(Suit.SPADE, Rank.NINE, 801);
        players[0].addCards(List.of(spade9a, spade9b));
        engine.playCards(0, List.of(spade9a, spade9b));

        // Player 1 has no spades, has ♣A, ♣4, ♦6 → should play ♣4+♦6 (not A)
        players[1].getHand().clear();
        Card clubA = new Card(Suit.CLUB, Rank.ACE, 802);
        Card club4 = new Card(Suit.CLUB, Rank.FOUR, 803);
        Card diamond6 = new Card(Suit.DIAMOND, Rank.SIX, 804);
        players[1].addCards(List.of(clubA, club4, diamond6));

        EasyAI ai = new EasyAI();
        List<Card> chosen = ai.chooseCards(players[1], engine);

        assertEquals(2, chosen.size(), "应出2张牌跟棒子");
        // A不应被当作填充牌打出
        for (Card c : chosen) {
            assertNotEquals(Rank.ACE, c.getRank(),
                "多牌填充时应保留A，出最小的非A牌。实际出了: " + c.getDisplayName());
        }
    }

    @Test
    void testLeadMultiDoesNotLeadSmallTrumpBangAtOpening() {
        // 开局手牌多时，不应主动甩小主棒子（会被对手大主管上并垫入分牌）
        Player[] players = new Player[]{
            new Player(0, "P0", false),
            new Player(1, "P1", false),
            new Player(2, "P2", false),
            new Player(3, "P3", false)
        };
        GameEngine engine = new GameEngine(players);
        engine.startNewRound();
        engine.declareTrump(0, Suit.HEART);
        List<Card> kittyCards = players[0].getHand().stream()
            .filter(c -> c.getRank() != Rank.SMALL_JOKER && c.getRank() != Rank.BIG_JOKER)
            .limit(6)
            .toList();
        engine.setKitty(kittyCards);

        Player leader = players[engine.getCurrentPlayerIndex()];
        leader.getHand().clear();
        // 小主棒子（红桃5×2，主为红桃、级为3，故红桃5为小主）+ 10 张互不成对的副牌单张，共 12 张（>10，属开局/中局）
        Card heart5a = new Card(Suit.HEART, Rank.FIVE, 800);
        Card heart5b = new Card(Suit.HEART, Rank.FIVE, 801);
        leader.addCards(List.of(heart5a, heart5b,
            new Card(Suit.SPADE, Rank.FOUR, 802),
            new Card(Suit.SPADE, Rank.SIX, 803),
            new Card(Suit.SPADE, Rank.SEVEN, 804),
            new Card(Suit.SPADE, Rank.EIGHT, 805),
            new Card(Suit.SPADE, Rank.NINE, 806),
            new Card(Suit.SPADE, Rank.JACK, 807),
            new Card(Suit.CLUB, Rank.FOUR, 808),
            new Card(Suit.CLUB, Rank.SIX, 809),
            new Card(Suit.CLUB, Rank.SEVEN, 810),
            new Card(Suit.CLUB, Rank.EIGHT, 811)));

        EasyAI ai = new EasyAI();
        assertNull(ai.chooseLeadMulti(leader, engine),
            "开局手牌多时不应主动领出小主棒子");
        // 退化为单张领出
        assertEquals(1, ai.chooseCards(leader, engine).size(),
            "开局应领出单张，而非甩小主棒子");
    }

    @Test
    void testLeadMultiLeadsSmallTrumpBangInEndgame() {
        // 残局（手牌≤10）时，小掉主是合理战术，应主动领出小主棒子清理弱主
        Player[] players = new Player[]{
            new Player(0, "P0", false),
            new Player(1, "P1", false),
            new Player(2, "P2", false),
            new Player(3, "P3", false)
        };
        GameEngine engine = new GameEngine(players);
        engine.startNewRound();
        engine.declareTrump(0, Suit.HEART);
        List<Card> kittyCards = players[0].getHand().stream()
            .filter(c -> c.getRank() != Rank.SMALL_JOKER && c.getRank() != Rank.BIG_JOKER)
            .limit(6)
            .toList();
        engine.setKitty(kittyCards);

        Player leader = players[engine.getCurrentPlayerIndex()];
        leader.getHand().clear();
        // 小主棒子（红桃5×2）+ 4 张单张，共 6 张（≤10，属残局）
        Card heart5a = new Card(Suit.HEART, Rank.FIVE, 800);
        Card heart5b = new Card(Suit.HEART, Rank.FIVE, 801);
        leader.addCards(List.of(heart5a, heart5b,
            new Card(Suit.SPADE, Rank.FOUR, 802),
            new Card(Suit.SPADE, Rank.SIX, 803),
            new Card(Suit.SPADE, Rank.SEVEN, 804),
            new Card(Suit.SPADE, Rank.EIGHT, 805)));

        EasyAI ai = new EasyAI();
        List<Card> chosen = ai.chooseLeadMulti(leader, engine);
        assertNotNull(chosen, "残局应主动领出小主棒子");
        assertEquals(2, chosen.size(), "小主棒子应为2张");
        assertEquals(PlayType.BANG, engine.determinePlayType(chosen), "应为棒子(BANG)类型");
        for (Card c : chosen) {
            assertEquals(Rank.FIVE, c.getRank(), "应领出红桃5小主棒子");
            assertEquals(Suit.HEART, c.getSuit());
        }
    }

    @Test
    void testFollowGrabTrumpPointsAsLastDefender() {
        // item 1：AI 作为本队最后一道防线（队友已出且未赢），墩面有可观分值（棒K/棒5）
        // 且对手用主牌花色赢着本墩时，应动用常主 ♥2 管上夺分，而非保守保留。
        Player[] players = new Player[]{
            new Player(0, "P0", false),
            new Player(1, "P1", false),
            new Player(2, "P2", false),
            new Player(3, "P3", false)
        };
        GameEngine engine = new GameEngine(players);
        engine.startNewRound();
        engine.declareTrump(0, Suit.HEART);
        List<Card> kittyCards = players[0].getHand().stream()
            .filter(c -> c.getRank() != Rank.SMALL_JOKER && c.getRank() != Rank.BIG_JOKER)
            .limit(6)
            .toList();
        engine.setKitty(kittyCards);

        // Player 0（对手）领出 ♥K（主牌，10 分），当前赢家
        players[0].getHand().clear();
        Card heartK = new Card(Suit.HEART, Rank.KING, 913);
        players[0].addCards(List.of(heartK));
        engine.playCard(0, heartK);

        // Player 1（AI 队友）跟 ♥5（5 分，压不过 K）→ 队友已出但未赢
        players[1].getHand().clear();
        Card heart5 = new Card(Suit.HEART, Rank.FIVE, 905);
        players[1].addCards(List.of(heart5));
        engine.playCard(1, heart5);

        // Player 2（对手）跟 ♥Q（压不过 K，0 分）
        players[2].getHand().clear();
        Card heartQ = new Card(Suit.HEART, Rank.QUEEN, 912);
        players[2].addCards(List.of(heartQ));
        engine.playCard(2, heartQ);

        // Player 3（AI，最后出牌）：♥2(常主)、♥6、♥9；只有 ♥2 能压过 ♥K
        players[3].getHand().clear();
        Card heart2 = new Card(Suit.HEART, Rank.TWO, 921);
        Card heart6 = new Card(Suit.HEART, Rank.SIX, 922);
        Card heart9 = new Card(Suit.HEART, Rank.NINE, 923);
        players[3].addCards(List.of(heart2, heart6, heart9));

        EasyAI ai = new EasyAI();
        Card chosen = ai.chooseCard(players[3], engine);

        assertEquals(Rank.TWO, chosen.getRank(),
            "墩面有 15 分且对手主牌花色赢着、AI 为最后防线时，应出常主 ♥2 管上夺分");
        assertEquals(Suit.HEART, chosen.getSuit());
    }

    @Test
    void testFollowDoesNotGrabTrumpPointsWhenPartnerNotPlayed() {
        // item 1 对照：队友尚未出牌时，AI 不是最后防线，应把决定权留给队友，
        // 保留常主 ♥2，出小主牌 ♥6 跟牌（即便墩面已有 10 分）。
        Player[] players = new Player[]{
            new Player(0, "P0", false),
            new Player(1, "P1", false),
            new Player(2, "P2", false),
            new Player(3, "P3", false)
        };
        GameEngine engine = new GameEngine(players);
        engine.startNewRound();
        engine.declareTrump(0, Suit.HEART);
        List<Card> kittyCards = players[0].getHand().stream()
            .filter(c -> c.getRank() != Rank.SMALL_JOKER && c.getRank() != Rank.BIG_JOKER)
            .limit(6)
            .toList();
        engine.setKitty(kittyCards);

        // Player 0（对手）领出 ♥K（10 分），当前赢家；AI 为 Player 1（第 2 位出牌，队友 Player 3 未出）
        players[0].getHand().clear();
        Card heartK = new Card(Suit.HEART, Rank.KING, 913);
        players[0].addCards(List.of(heartK));
        engine.playCard(0, heartK);

        players[1].getHand().clear();
        Card heart2 = new Card(Suit.HEART, Rank.TWO, 921);
        Card heart6 = new Card(Suit.HEART, Rank.SIX, 922);
        Card heart9 = new Card(Suit.HEART, Rank.NINE, 923);
        players[1].addCards(List.of(heart2, heart6, heart9));

        EasyAI ai = new EasyAI();
        Card chosen = ai.chooseCard(players[1], engine);

        assertNotEquals(Rank.TWO, chosen.getRank(),
            "队友未出牌、AI 非最后防线时应保留常主 ♥2，交由队友管上");
        assertFalse(ai.isSpecialTrump(chosen, engine.getTrumpInfo()),
            "应出非特殊主牌（♥6/♥9），实际出了: " + chosen.getRank() + " " + chosen.getSuit());
    }

    @Test
    void testVoidRuffsToGrabPointsAsLastToPlay() {
        // item 3：AI 无领出花色、对手正赢着本墩且墩面有分、AI 又是本墩最后一位出牌时，
        // 应主动用主牌管上夺分，而不是跑别的花色把分白送对手。
        Player[] players = new Player[]{
            new Player(0, "P0", false),
            new Player(1, "P1", false),
            new Player(2, "P2", false),
            new Player(3, "P3", false)
        };
        GameEngine engine = new GameEngine(players);
        engine.startNewRound();
        engine.declareTrump(0, Suit.HEART);
        List<Card> kittyCards = players[0].getHand().stream()
            .filter(c -> c.getRank() != Rank.SMALL_JOKER && c.getRank() != Rank.BIG_JOKER)
            .limit(6)
            .toList();
        engine.setKitty(kittyCards);

        // Player 0（对手）领出 ♠5（副牌，5 分）
        players[0].getHand().clear();
        Card spade5 = new Card(Suit.SPADE, Rank.FIVE, 500);
        players[0].addCards(List.of(spade5));
        engine.playCard(0, spade5);

        // Player 1（AI 队友）跟 ♠4（压不过，0 分）
        players[1].getHand().clear();
        Card spade4 = new Card(Suit.SPADE, Rank.FOUR, 501);
        players[1].addCards(List.of(spade4));
        engine.playCard(1, spade4);

        // Player 2（对手）跟 ♠K（10 分，K>5 → 对手赢着本墩），墩面累计 15 分
        players[2].getHand().clear();
        Card spadeK = new Card(Suit.SPADE, Rank.KING, 502);
        players[2].addCards(List.of(spadeK));
        engine.playCard(2, spadeK);

        // Player 3（AI，最后出牌）：无黑桃，持 ♥4（主牌，可管上）与 ♣7（无分副牌，可安全垫）
        players[3].getHand().clear();
        Card heart4 = new Card(Suit.HEART, Rank.FOUR, 503);
        Card club7 = new Card(Suit.CLUB, Rank.SEVEN, 504);
        players[3].addCards(List.of(heart4, club7));

        EasyAI ai = new EasyAI();
        Card chosen = ai.chooseCard(players[3], engine);

        assertEquals(Suit.HEART, chosen.getSuit(),
            "对手赢着 15 分、AI 为最后出牌时，应用主牌 ♥4 管上夺分，而非垫 ♣7 送分");
        assertEquals(Rank.FOUR, chosen.getRank());
    }

    @Test
    void testVoidRuffsHighValueTrickAsLastDefender() {
        // item 3：AI 非最后出牌，但队友已出且未赢、对手正用高分墩(≥10)赢着，
        // AI 作为本队最后防线应管上夺分，而不是跑别的花色。
        Player[] players = new Player[]{
            new Player(0, "P0", false),
            new Player(1, "P1", false),
            new Player(2, "P2", false),
            new Player(3, "P3", false)
        };
        GameEngine engine = new GameEngine(players);
        engine.startNewRound();
        engine.declareTrump(0, Suit.HEART);
        List<Card> kittyCards = players[0].getHand().stream()
            .filter(c -> c.getRank() != Rank.SMALL_JOKER && c.getRank() != Rank.BIG_JOKER)
            .limit(6)
            .toList();
        engine.setKitty(kittyCards);

        // Player 0（AI 队友）领出 ♠5（5 分）
        players[0].getHand().clear();
        Card spade5 = new Card(Suit.SPADE, Rank.FIVE, 510);
        players[0].addCards(List.of(spade5));
        engine.playCard(0, spade5);

        // Player 1（对手）跟 ♠K（10 分，K>5 → 对手赢着本墩），墩面 15 分
        players[1].getHand().clear();
        Card spadeK = new Card(Suit.SPADE, Rank.KING, 511);
        players[1].addCards(List.of(spadeK));
        engine.playCard(1, spadeK);

        // Player 2（AI，第 3 位出牌，队友 P0 已出且未赢）：无黑桃，持 ♥4（主牌）与 ♣7（无分副牌）
        players[2].getHand().clear();
        Card heart4 = new Card(Suit.HEART, Rank.FOUR, 512);
        Card club7 = new Card(Suit.CLUB, Rank.SEVEN, 513);
        players[2].addCards(List.of(heart4, club7));

        EasyAI ai = new EasyAI();
        Card chosen = ai.chooseCard(players[2], engine);

        assertEquals(Suit.HEART, chosen.getSuit(),
            "对手用 15 分墩赢着、AI 为本队最后防线时，应用主牌 ♥4 管上夺分");
        assertEquals(Rank.FOUR, chosen.getRank());
    }

    @Test
    void testVoidDoesNotRuffWhenNoPointsAndCanDiscard() {
        // item 3 对照：对手赢着本墩但墩面无分、且有无分副牌可垫时，
        // 不应浪费主牌管上，应安全垫牌。
        Player[] players = new Player[]{
            new Player(0, "P0", false),
            new Player(1, "P1", false),
            new Player(2, "P2", false),
            new Player(3, "P3", false)
        };
        GameEngine engine = new GameEngine(players);
        engine.startNewRound();
        engine.declareTrump(0, Suit.HEART);
        List<Card> kittyCards = players[0].getHand().stream()
            .filter(c -> c.getRank() != Rank.SMALL_JOKER && c.getRank() != Rank.BIG_JOKER)
            .limit(6)
            .toList();
        engine.setKitty(kittyCards);

        // Player 0（对手）领出 ♠9（0 分）
        players[0].getHand().clear();
        Card spade9 = new Card(Suit.SPADE, Rank.NINE, 520);
        players[0].addCards(List.of(spade9));
        engine.playCard(0, spade9);

        // Player 1（AI 队友）跟 ♠4（压不过，0 分）
        players[1].getHand().clear();
        Card spade4 = new Card(Suit.SPADE, Rank.FOUR, 521);
        players[1].addCards(List.of(spade4));
        engine.playCard(1, spade4);

        // Player 2（对手）跟 ♠J（0 分，J>9 → 对手赢着本墩），墩面 0 分
        players[2].getHand().clear();
        Card spadeJ = new Card(Suit.SPADE, Rank.JACK, 522);
        players[2].addCards(List.of(spadeJ));
        engine.playCard(2, spadeJ);

        // Player 3（AI，最后出牌）：无黑桃，持 ♥4（主牌）与 ♣7（无分副牌，应安全垫）
        players[3].getHand().clear();
        Card heart4 = new Card(Suit.HEART, Rank.FOUR, 523);
        Card club7 = new Card(Suit.CLUB, Rank.SEVEN, 524);
        players[3].addCards(List.of(heart4, club7));

        EasyAI ai = new EasyAI();
        Card chosen = ai.chooseCard(players[3], engine);

        assertFalse(engine.getTrumpInfo().isTrump(chosen),
            "墩面无分时不应浪费主牌管上，应垫无分副牌 ♣7，实际出了: "
                + chosen.getRank() + " " + chosen.getSuit());
    }

    @Test
    void testLeadFromTrumpOnlyKeepsBangIntact() {
        // 只剩主牌被迫领出单张时，不应拆散最小的主牌棒子（明明是棒牌却拆开出）
        Player[] players = new Player[]{
            new Player(0, "P0", false),
            new Player(1, "P1", false),
            new Player(2, "P2", false),
            new Player(3, "P3", false)
        };
        GameEngine engine = new GameEngine(players);
        engine.startNewRound();
        engine.declareTrump(0, Suit.HEART);
        List<Card> kittyCards = players[0].getHand().stream()
            .filter(c -> c.getRank() != Rank.SMALL_JOKER && c.getRank() != Rank.BIG_JOKER)
            .limit(6)
            .toList();
        engine.setKitty(kittyCards);

        Player leader = players[engine.getCurrentPlayerIndex()];
        leader.getHand().clear();
        // 全主牌手（主为红桃）：最小的 ♥4 为棒子，其余为更大的单张；手牌 12 张（>10 非残局，
        // 故不会主动甩小主棒子，退化为单张领出）。老逻辑会领最小的 ♥4 从而拆散棒子。
        Card heart4a = new Card(Suit.HEART, Rank.FOUR, 800);
        Card heart4b = new Card(Suit.HEART, Rank.FOUR, 801);
        leader.addCards(List.of(heart4a, heart4b,
            new Card(Suit.HEART, Rank.FIVE, 802),
            new Card(Suit.HEART, Rank.SIX, 803),
            new Card(Suit.HEART, Rank.SEVEN, 804),
            new Card(Suit.HEART, Rank.EIGHT, 805),
            new Card(Suit.HEART, Rank.NINE, 806),
            new Card(Suit.HEART, Rank.TEN, 807),
            new Card(Suit.HEART, Rank.JACK, 808),
            new Card(Suit.HEART, Rank.QUEEN, 809),
            new Card(Suit.HEART, Rank.KING, 810),
            new Card(Suit.HEART, Rank.ACE, 811)));

        EasyAI ai = new EasyAI();
        List<Card> chosen = ai.chooseCards(leader, engine);

        assertEquals(1, chosen.size(), "非残局全主牌时退化为单张领出");
        Card lead = chosen.get(0);
        assertNotEquals(Rank.FOUR, lead.getRank(),
            "不应拆散最小的 ♥4 棒子，实际领出: " + lead.getRank());
        assertEquals(0, lead.getPoints(),
            "领出的主牌应为非分牌，避免主动送分，实际领出: " + lead.getRank());
        long remainingFours = leader.getHand().stream().filter(c -> c.getRank() == Rank.FOUR).count();
        assertEquals(2, remainingFours, "♥4 棒子应完整保留在手中");
    }

    @Test
    void testLeadFromTrumpOnlyAvoidsPointCard() {
        // 只剩主牌领出单张时，优先非分牌，不主动送出主牌花色的 5/10/K
        Player[] players = new Player[]{
            new Player(0, "P0", false),
            new Player(1, "P1", false),
            new Player(2, "P2", false),
            new Player(3, "P3", false)
        };
        GameEngine engine = new GameEngine(players);
        engine.startNewRound();
        engine.declareTrump(0, Suit.HEART);
        List<Card> kittyCards = players[0].getHand().stream()
            .filter(c -> c.getRank() != Rank.SMALL_JOKER && c.getRank() != Rank.BIG_JOKER)
            .limit(6)
            .toList();
        engine.setKitty(kittyCards);

        Player leader = players[engine.getCurrentPlayerIndex()];
        leader.getHand().clear();
        // 全主牌手，最小的两张是分牌 ♥5、♥10；老逻辑按牌力最小会领出 ♥5（送分）
        leader.addCards(List.of(
            new Card(Suit.HEART, Rank.FIVE, 802),
            new Card(Suit.HEART, Rank.SEVEN, 804),
            new Card(Suit.HEART, Rank.TEN, 807),
            new Card(Suit.HEART, Rank.JACK, 808),
            new Card(Suit.HEART, Rank.KING, 810)));

        EasyAI ai = new EasyAI();
        Card lead = ai.chooseCard(leader, engine);

        assertEquals(0, lead.getPoints(),
            "应领出非分主牌（♥7/♥J），避免送出 ♥5/♥10/♥K，实际领出: " + lead.getRank());
        assertEquals(Rank.SEVEN, lead.getRank(), "最小的非分主牌应为 ♥7");
    }

    @Test
    void testFollowKeepsPairIntactWhenDiscarding() {
        // item 4：跟副牌出小牌时，不应拆散棒子(对子)。
        // 手握 ♣4♣4 棒子 + ♣8 单张，领出 ♣9（0 分、压不过）时应垫 ♣8 保留棒子，而非拆出 ♣4。
        Player[] players = new Player[]{
            new Player(0, "P0", false),
            new Player(1, "P1", false),
            new Player(2, "P2", false),
            new Player(3, "P3", false)
        };
        GameEngine engine = new GameEngine(players);
        engine.startNewRound();
        engine.declareTrump(0, Suit.HEART);
        List<Card> kittyCards = players[0].getHand().stream()
            .filter(c -> c.getRank() != Rank.SMALL_JOKER && c.getRank() != Rank.BIG_JOKER)
            .limit(6)
            .toList();
        engine.setKitty(kittyCards);

        // Player 0 领出 ♣9（0 分）
        players[0].getHand().clear();
        Card club9 = new Card(Suit.CLUB, Rank.NINE, 700);
        players[0].addCards(List.of(club9));
        engine.playCard(0, club9);

        // Player 1（AI）：♣4♣4（棒子）+ ♣8（单张），应跟 ♣8 保棒，不拆 ♣4
        players[1].getHand().clear();
        Card club4a = new Card(Suit.CLUB, Rank.FOUR, 701);
        Card club4b = new Card(Suit.CLUB, Rank.FOUR, 702);
        Card club8 = new Card(Suit.CLUB, Rank.EIGHT, 703);
        players[1].addCards(List.of(club4a, club4b, club8));

        EasyAI ai = new EasyAI();
        Card chosen = ai.chooseCard(players[1], engine);

        assertEquals(Rank.EIGHT, chosen.getRank(),
            "应垫单张 ♣8 保留 ♣4 棒子，实际出了: " + chosen.getRank());
        long remainingFours = players[1].getHand().stream()
            .filter(c -> c.getRank() == Rank.FOUR).count();
        assertEquals(2, remainingFours, "♣4 棒子应完整保留在手中");
    }
}


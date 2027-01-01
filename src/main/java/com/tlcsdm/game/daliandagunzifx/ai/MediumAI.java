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
import com.tlcsdm.game.daliandagunzifx.tracker.CardTracker;

import java.util.*;
import java.util.stream.Collectors;

public class MediumAI implements AIStrategy {

    private final CardTracker cardTracker;
    private final EasyAI easyAI;

    public MediumAI(CardTracker cardTracker) {
        this.cardTracker = cardTracker;
        this.easyAI = new EasyAI();
    }

    @Override
    public void setAggressive(boolean aggressive) {
        easyAI.setAggressive(aggressive);
    }

    @Override
    public Suit chooseTrumpSuit(Player player, Rank trumpRank, int minRequired) {
        // Pick strongest suit: most cards of suit + trump rank cards in that suit
        Map<Suit, Integer> trumpRankCounts = new EnumMap<>(Suit.class);
        Map<Suit, Integer> suitCounts = new EnumMap<>(Suit.class);

        for (Card card : player.getHand()) {
            if (card.getSuit() == null) continue;
            suitCounts.merge(card.getSuit(), 1, Integer::sum);
            if (card.getRank() == trumpRank) {
                trumpRankCounts.merge(card.getSuit(), 1, Integer::sum);
            }
        }

        Suit bestSuit = null;
        int bestScore = 0;
        for (Suit suit : Suit.values()) {
            int trumpRankCount = trumpRankCounts.getOrDefault(suit, 0);
            if (trumpRankCount < minRequired) continue;
            // Score = total cards in suit + bonus for trump rank cards in suit
            int score = suitCounts.getOrDefault(suit, 0) + trumpRankCount;
            if (score > bestScore) {
                bestScore = score;
                bestSuit = suit;
            }
        }
        return bestSuit;
    }

    @Override
    public List<Card> chooseKittyCards(Player player, List<Card> kitty, TrumpInfo trumpInfo) {
        List<Card> hand = new ArrayList<>(player.getHand());

        // Count cards per effective suit to identify long/short suits
        Map<Suit, Integer> suitCounts = new EnumMap<>(Suit.class);
        for (Card card : hand) {
            Suit effective = trumpInfo.getEffectiveSuit(card);
            if (effective != null) {
                suitCounts.merge(effective, 1, Integer::sum);
            }
        }

        // Sort by keep score ascending: lowest score cards are discarded first
        hand.sort(Comparator.comparingInt(c -> getKeepScore(c, trumpInfo, suitCounts)));
        return KittyHelper.selectKitty(hand, trumpInfo);
    }

    private int getKeepScore(Card card, TrumpInfo trumpInfo, Map<Suit, Integer> suitCounts) {
        // Higher score = keep, lower score = discard first
        if (trumpInfo.isTrump(card)) {
            return 1000 + trumpInfo.getCardStrength(card);
        }

        Suit effective = trumpInfo.getEffectiveSuit(card);
        int suitLength = effective != null ? suitCounts.getOrDefault(effective, 0) : 0;
        int points = card.getPoints();

        // A是最大的非主牌，必须保留
        if (card.getRank() == Rank.ACE) return 600 + suitLength;
        // Point cards: always keep
        if (points > 0) return 500 + points + suitLength;
        // Long suits are worth keeping (>=5 cards)
        if (suitLength >= 5) return 200 + card.getRank().getValue() + suitLength * 10;
        // Short weak suits should be discarded
        return card.getRank().getValue() + suitLength * 10;
    }

    @Override
    public Card chooseCard(Player player, GameEngine engine) {
        List<Card> validCards = easyAI.getValidCards(player, engine);

        if (engine.getTrickCardsPlayed() == 0) {
            return chooseLeadCard(player, validCards, engine);
        }
        return chooseFollowCard(player, validCards, engine);
    }

    @Override
    public List<Card> chooseCards(Player player, GameEngine engine) {
        PlayType trickType = engine.getCurrentTrickPlayType();
        if (trickType == null) {
            // 领出时考虑主动出对子(棒子)或滚子，但须借记牌器确认"小主组合"不会被末家大主管上
            List<Card> leadMulti = easyAI.chooseLeadMulti(player, engine);
            if (leadMulti != null && isSafeLeadMulti(player, leadMulti, engine)) {
                return leadMulti;
            }
            return List.of(chooseCard(player, engine));
        }
        int requiredCount = switch (trickType) {
            case SINGLE -> 1;
            case PAIR, BANG -> 2;
            case GUNZI -> 3;
        };
        if (requiredCount == 1) {
            return List.of(chooseCard(player, engine));
        }
        return chooseMultiFollowCards(player, engine, requiredCount);
    }

    private List<Card> chooseMultiFollowCards(Player player, GameEngine engine, int requiredCount) {
        TrumpInfo trumpInfo = engine.getTrumpInfo();
        Card leadCard = engine.getCurrentTrick()[engine.getCurrentTrickLeader()];
        Suit leadSuit = trumpInfo.getEffectiveSuit(leadCard);

        List<Card> suitCards = new ArrayList<>();
        List<Card> trumpCards = new ArrayList<>();
        List<Card> otherCards = new ArrayList<>();
        for (Card card : player.getHand()) {
            Suit effective = trumpInfo.getEffectiveSuit(card);
            if (effective == leadSuit) {
                suitCards.add(card);
            } else if (trumpInfo.isTrump(card)) {
                trumpCards.add(card);
            } else {
                otherCards.add(card);
            }
        }

        // 棒子/滚子跟牌规则：仅死棒模式下管不上时需按"保持牌组完整"原则出牌。
        // 活棒模式（默认）下不强制保持牌组，管不上时改为打出几张最小的散牌。
        PlayType leadType = engine.getCurrentTrickPlayType();
        if (!engine.isLiveBang()
            && (leadType == PlayType.BANG || leadType == PlayType.GUNZI)
            && suitCards.size() >= requiredCount) {
            List<Card> matchingGroup = easyAI.buildSuitFollow(suitCards, leadType, trumpInfo);
            if (matchingGroup != null) {
                return matchingGroup;
            }
        }

        boolean partnerWinning = easyAI.isPartnerWinning(player, engine);

        // 跟花色牌按强度升序，但保留特殊主牌
        // 队友没赢时额外避免出分牌（5/10/K），防止给对方送分
        suitCards.sort(Comparator.comparingInt(c -> {
            int strength = trumpInfo.getCardStrength(c);
            if (easyAI.isSpecialTrump(c, trumpInfo)) return strength + EasyAI.SORT_PRIORITY_OFFSET;
            if (!partnerWinning && c.getPoints() > 0) return strength + EasyAI.POINT_CARD_PENALTY_OFFSET;
            return strength;
        }));
        // Sort other cards: non-point weakest first, 保留A（非常有价值的单出牌）
        otherCards.sort(Comparator.comparingInt(c -> {
            int base = trumpInfo.getCardStrength(c);
            if (c.getPoints() > 0) return base + EasyAI.SORT_PRIORITY_OFFSET;
            if (c.getRank() == Rank.ACE) return base + EasyAI.POINT_CARD_PENALTY_OFFSET;
            return base;
        }));
        // Sort trump cards: weakest first, special trumps last
        trumpCards.sort(Comparator.comparingInt(c -> {
            int strength = trumpInfo.getCardStrength(c);
            if (easyAI.isSpecialTrump(c, trumpInfo)) return strength + EasyAI.SORT_PRIORITY_OFFSET;
            return strength;
        }));

        List<Card> result = new ArrayList<>();
        // Must play suit cards first
        for (Card card : suitCards) {
            if (result.size() >= requiredCount) break;
            result.add(card);
        }
        // Fill with other cards if not enough suit cards
        if (result.size() < requiredCount) {
            int remaining = requiredCount - result.size();
            if (partnerWinning) {
                // 队友赢时优先垫非主牌分牌
                otherCards.sort(Comparator.comparingInt((Card c) -> c.getPoints()).reversed()
                    .thenComparingInt(trumpInfo::getCardStrength));
                for (Card card : otherCards) {
                    if (result.size() >= requiredCount) break;
                    result.add(card);
                }
                // 非主牌不够再用主牌
                for (Card card : trumpCards) {
                    if (result.size() >= requiredCount) break;
                    result.add(card);
                }
            } else {
                // 队友没赢，尝试用主牌管上（需要能组成完整的棒子/滚子才有意义）
                List<Card> winningTrumpGroup = easyAI.findWinningTrumpGroup(
                    trumpCards, engine, remaining, trumpInfo);
                if (winningTrumpGroup != null) {
                    result.addAll(winningTrumpGroup);
                } else {
                    // 无法用主牌管上，优先垫非主牌（避免浪费主牌）
                    for (Card card : otherCards) {
                        if (result.size() >= requiredCount) break;
                        result.add(card);
                    }
                    // 非主牌不够时才用主牌（被迫出牌，不是为了管上）
                    for (Card card : trumpCards) {
                        if (result.size() >= requiredCount) break;
                        if (!result.contains(card)) {
                            result.add(card);
                        }
                    }
                }
            }
        }
        return result;
    }

    private Card chooseLeadCard(Player player, List<Card> validCards, GameEngine engine) {
        TrumpInfo trumpInfo = engine.getTrumpInfo();
        int partnerIndex = (player.getId() + 2) % 4;
        int opp1 = (player.getId() + 1) % 4;
        int opp3 = (player.getId() + 3) % 4;

        // Partition cards by effective suit
        Map<Suit, List<Card>> suitCards = new EnumMap<>(Suit.class);
        List<Card> trumpCards = new ArrayList<>();
        for (Card card : validCards) {
            Suit effective = trumpInfo.getEffectiveSuit(card);
            if (effective != null) {
                suitCards.computeIfAbsent(effective, k -> new ArrayList<>()).add(card);
            } else {
                trumpCards.add(card);
            }
        }

        // 1. 任何花色有A优先安全领出
        for (Map.Entry<Suit, List<Card>> entry : suitCards.entrySet()) {
            for (Card card : entry.getValue()) {
                if (card.getRank() == Rank.ACE) return card;
            }
        }

        // 冒险策略：主动领出最大的非分副牌争夺控制权（赌它够大），而非保守掉小牌
        if (easyAI.isAggressive()) {
            Card gamble = easyAI.chooseAggressiveLead(suitCards, trumpInfo);
            if (gamble != null) return gamble;
        }

        // 兑现"绝对赢张"(boss)：借助记牌器判断某门副牌是否已是场上最大，且两名对手均未被
        // 标记缺该门（不会用主牌毙），领出它可稳拿该墩并保持控制权。这是对原有"仅领 A、
        // 否则领最大非分牌"策略的增强——例如当 A 已出尽时主动兑现 K，避免被对手后手憋死或毙掉。
        Card boss = findBossLead(player, engine);
        if (boss != null) {
            return boss;
        }

        // Score each suit considering tracked void information
        // 同时考虑短套策略（制造缺门）
        Suit bestSuit = null;
        int bestScore = -1;
        for (Map.Entry<Suit, List<Card>> entry : suitCards.entrySet()) {
            Suit suit = entry.getKey();
            int size = entry.getValue().size();
            int score = size * 10;
            // Bonus if opponents are void (they can't follow suit)
            if (cardTracker.isVoid(opp1, suit)) score += 20;
            if (cardTracker.isVoid(opp3, suit)) score += 20;
            // Penalty if partner is void
            if (cardTracker.isVoid(partnerIndex, suit)) score -= 30;
            // Prefer suits with fewer remaining cards (easier to exhaust)
            score += Math.max(0, 26 - cardTracker.getRemainingCount(suit));
            // 短套加分：1-2张的短套有制造缺门价值
            if (size <= EasyAI.SHORT_SUIT_THRESHOLD) score += 15;
            if (score > bestScore) {
                bestScore = score;
                bestSuit = suit;
            }
        }

        if (bestSuit != null) {
            List<Card> cards = suitCards.get(bestSuit);
            // 优先选非分牌(避免主动送10/K/5)
            Optional<Card> nonPointLead = cards.stream()
                .filter(c -> c.getPoints() == 0)
                .max(Comparator.comparingInt(trumpInfo::getCardStrength));
            if (nonPointLead.isPresent()) return nonPointLead.get();
            return cards.stream()
                .max(Comparator.comparingInt(trumpInfo::getCardStrength))
                .orElse(validCards.get(0));
        }

        // 只剩主牌：先借记牌器找出"对手（含末家）已无法盖过"的最小非特殊主牌（boss 主牌），
        // 稳赢此墩并逼出对手主牌；找不到绝对赢张时才退回领出最小非特殊主牌（省下大主牌控场）。
        // 这正是对「掉主时没考虑末家会出 2/主牌级/王」的修复：确认全场没有更大的主牌能管上才主动领。
        List<Card> nonSpecialTrump = trumpCards.stream()
            .filter(c -> !easyAI.isSpecialTrump(c, trumpInfo))
            .collect(Collectors.toList());
        if (!nonSpecialTrump.isEmpty()) {
            Card bossTrump = nonSpecialTrump.stream()
                .filter(c -> isBossTrump(player, c, engine))
                .min(Comparator.comparingInt(trumpInfo::getCardStrength))
                .orElse(null);
            if (bossTrump != null) {
                return bossTrump;
            }
            return nonSpecialTrump.stream()
                .min(easyAI.leadTrumpComparator(player.getHand(), trumpInfo))
                .orElse(nonSpecialTrump.get(0));
        }
        return validCards.stream()
            .min(Comparator.comparingInt(trumpInfo::getCardStrength))
            .orElse(validCards.get(0));
    }

    /**
     * 判断 EasyAI 给出的领出组合是否安全可出。强副牌(A/K)棒/滚属非主牌组合，照常领出；
     * 若是「小主棒/滚」（小主牌成组的小掉主），须借记牌器确认该主牌为绝对赢张
     * （场上含末家都没有更大的主牌能管上），否则放弃该组合、改走单张领出，
     * 避免盲目甩小主棒/滚被对手大主管上倒送分（issue #219：掉主考虑末家）。
     * <p>供 HardAI 领出时复用同一安全判断（{@code fallbackAI.isSafeLeadMulti}）。
     */
    public boolean isSafeLeadMulti(Player player, List<Card> leadMulti, GameEngine engine) {
        TrumpInfo trumpInfo = engine.getTrumpInfo();
        Card sample = leadMulti.get(0);
        if (!trumpInfo.isTrump(sample)) {
            return true;
        }
        // 小主组合不含分牌时，即便被末家大主管上也不送分，允许清主；
        // 含分牌(5/10/K)时才要求为绝对赢张，避免被末家大主管上倒送分。
        boolean hasPoints = leadMulti.stream().anyMatch(c -> c.getPoints() > 0);
        if (!hasPoints) {
            return true;
        }
        // 领出组合为 N 张同型：须确认对手无法凑出「更大的同型组合」(N 张同花色同点数更大主牌)管上，
        // 才算安全。单张领出 N=1 时退化为「没有任何更大的单张主牌」。
        return isBossTrumpForGroup(player, sample, engine, leadMulti.size());
    }

    /**
     * 单张版「绝对赢张主牌」判断（{@code groupSize == 1}）：场上（未打出、不在自己手中）没有任何更大的单张主牌。
     * 用于被迫只能领单张主牌时，领出对手（含末家）都无法管上的最小主牌，稳赢并逼出对手主牌。
     */
    private boolean isBossTrump(Player player, Card card, GameEngine engine) {
        return isBossTrumpForGroup(player, card, engine, 1);
    }

    /**
     * 借助记牌器判断以 {@code card} 为代表的 {@code groupSize} 张同型主牌领出是否为「绝对赢张」：
     * 统计场上（未打出、不在自己手中）每个<strong>更大的主牌 (花色,点数)</strong> 的剩余张数，
     * 只要某一 (花色,点数) 的剩余张数 ≥ {@code groupSize}（对手足以凑出更大的同型组合），即非绝对赢张。
     * <p>
     * 对单张领出（{@code groupSize == 1}）等价于「存在任一更大单张主牌即非赢张」；对棒/滚领出则要求对手能凑出
     * <strong>更大的同型棒/滚</strong>——一张更大的单张并不能管住一对/一滚（回应 CodeRabbit：组合安全性）。
     * 对全场所有未知主牌保守取威胁，故只在真正不可被压时才返回 {@code true}，不会误判为可赢。
     */
    private boolean isBossTrumpForGroup(Player player, Card card, GameEngine engine, int groupSize) {
        TrumpInfo trumpInfo = engine.getTrumpInfo();
        int strength = trumpInfo.getCardStrength(card);
        List<Card> candidates = new ArrayList<>();
        candidates.addAll(cardTracker.getRankRemainingCards(Rank.BIG_JOKER));
        candidates.addAll(cardTracker.getRankRemainingCards(Rank.SMALL_JOKER));
        candidates.addAll(cardTracker.getRankRemainingCards(Rank.TWO));
        candidates.addAll(cardTracker.getRankRemainingCards(trumpInfo.getTrumpRank()));
        if (trumpInfo.getTrumpSuit() != null) {
            candidates.addAll(cardTracker.getSuitRemainingCards(trumpInfo.getTrumpSuit()));
        }
        // 先按 id 去重（同一张牌可能同时出现在点数/花色两份剩余列表里），再按 (花色,点数) 统计剩余张数
        Set<Card> uniqueHigher = new HashSet<>();
        for (Card c : candidates) {
            if (!trumpInfo.isTrump(c)) {
                continue;
            }
            // 更大的主牌若在自己手中则不构成威胁；否则（可能落在任一对手/末家手里）保守视为威胁
            if (player.getHand().contains(c)) {
                continue;
            }
            if (trumpInfo.getCardStrength(c) > strength) {
                uniqueHigher.add(c);
            }
        }
        Map<String, Integer> higherCounts = new HashMap<>();
        for (Card c : uniqueHigher) {
            String key = (c.getSuit() == null ? "JOKER" : c.getSuit().name()) + "_" + c.getRank().name();
            higherCounts.merge(key, 1, Integer::sum);
        }
        for (int cnt : higherCounts.values()) {
            if (cnt >= groupSize) {
                return false;
            }
        }
        return true;
    }

    /**
     * 领出时寻找可安全兑现的"绝对赢张"(boss)：某门副牌中所有比它大的同门牌都已打出
     * （或握在自己手中），且两名对手均未被标记为缺该门，则领出它几乎必定赢墩并保持控制权。
     * 找不到这样的牌时返回 null。供 MediumAI 领出及 HardAI 领出快捷判断共用。
     *
     * @param player 当前领出的玩家
     * @param engine 游戏引擎
     * @return 可安全兑现的 boss 牌；没有时返回 null
     */
    public Card findBossLead(Player player, GameEngine engine) {
        TrumpInfo trumpInfo = engine.getTrumpInfo();
        int opp1 = (player.getId() + 1) % 4;
        int opp3 = (player.getId() + 3) % 4;

        Map<Suit, List<Card>> suitCards = new EnumMap<>(Suit.class);
        for (Card card : player.getHand()) {
            Suit effective = trumpInfo.getEffectiveSuit(card);
            if (effective != null) {
                suitCards.computeIfAbsent(effective, k -> new ArrayList<>()).add(card);
            }
        }

        Card best = null;
        int bestStrength = -1;
        for (Map.Entry<Suit, List<Card>> entry : suitCards.entrySet()) {
            Suit suit = entry.getKey();
            // 对手已知缺该门，可能用主牌毙，兑现不安全
            if (cardTracker.isVoid(opp1, suit) || cardTracker.isVoid(opp3, suit)) {
                continue;
            }
            for (Card card : entry.getValue()) {
                if (isBossCard(player, card, suit, trumpInfo)) {
                    int strength = trumpInfo.getCardStrength(card);
                    if (strength > bestStrength) {
                        best = card;
                        bestStrength = strength;
                    }
                }
            }
        }
        return best;
    }

    /**
     * 判断某张副牌是否为所在花色的"绝对赢张"：场上（未打出）比它更大的同门副牌都在自己手中，
     * 即没有对手还能在该花色上压过它。
     */
    private boolean isBossCard(Player player, Card card, Suit suit, TrumpInfo trumpInfo) {
        int strength = trumpInfo.getCardStrength(card);
        for (Card remaining : cardTracker.getSuitRemainingCards(suit)) {
            // 该门中的主牌级/2 等属于主牌，不参与副牌大小比较
            if (trumpInfo.isTrump(remaining)) {
                continue;
            }
            if (trumpInfo.getCardStrength(remaining) > strength
                    && !player.getHand().contains(remaining)) {
                return false;
            }
        }
        return true;
    }

    private Card chooseFollowCard(Player player, List<Card> validCards, GameEngine engine) {
        TrumpInfo trumpInfo = engine.getTrumpInfo();
        Card leadCard = engine.getCurrentTrick()[engine.getCurrentTrickLeader()];
        Suit leadSuit = trumpInfo.getEffectiveSuit(leadCard);

        List<Card> suitCards = new ArrayList<>();
        List<Card> trumpCards = new ArrayList<>();
        List<Card> nonTrumpCards = new ArrayList<>();

        for (Card card : validCards) {
            Suit effective = trumpInfo.getEffectiveSuit(card);
            if (effective == leadSuit) {
                suitCards.add(card);
            } else if (trumpInfo.isTrump(card)) {
                trumpCards.add(card);
            } else {
                nonTrumpCards.add(card);
            }
        }

        if (!suitCards.isEmpty()) {
            return chooseSuitFollow(player, suitCards, engine);
        }

        boolean partnerWinning = easyAI.isPartnerWinning(player, engine);

        // Consider if it's worth using trump based on trick points
        if (!trumpCards.isEmpty() && !partnerWinning) {
            int trickPoints = calculateCurrentTrickPoints(engine);
            // 检查非主牌中是否有无分牌可以安全垫
            boolean hasNonPointNonTrump = nonTrumpCards.stream()
                .anyMatch(c -> c.getPoints() == 0 && !easyAI.isSpecialTrump(c, trumpInfo));
            // 冒险策略：无花色可跟时，仅在本墩有分（trickPoints > 0）时才用主牌毙，
            // 无分墩没有抢的价值，仍按常规垫牌，避免无谓浪费主牌。
            // 注意此处与 chooseSuitFollow 中"有同花色可跟时即便无分也争墩"的判断不同：
            // 跟花色用的是副牌、成本低，值得为夺取控制权而争；毙分需消耗主牌，仅在有分时才划算。
            // item 5：去掉"最后一位(getTrickCardsPlayed()==3)即便 0 分也强制毙"——
            // 最后一位出牌时 hasPartnerPlayed 恒为真，有分的情况已由
            // "hasPartnerPlayed && trickPoints > 0" 覆盖；0 分墩有安全副牌可垫时应垫牌而非浪费主牌。
            // item 3：队友已出且未赢（AI 为本队最后一道防线）时，只要墩面有分就管上夺分，
            // 不把分白送给对手——即"对门能管上却跑别的牌"的修复。
            if (trickPoints >= 10
                || !hasNonPointNonTrump || (easyAI.isAggressive() && trickPoints > 0)
                || (easyAI.hasPartnerPlayed(player, engine) && trickPoints > 0)) {
                // 检查后续对手是否也缺该花色（会用主牌毙），需要选更大的主牌
                boolean hasSubsequentOpponentVoid = isSubsequentOpponentVoid(player, engine, leadSuit);

                List<Card> candidates;
                if (hasSubsequentOpponentVoid) {
                    // 后续对手也缺门，他们也会用主牌毙 → 放宽限制，允许使用2
                    candidates = trumpCards.stream()
                        .filter(c -> c.getRank() != Rank.BIG_JOKER
                            && c.getRank() != Rank.SMALL_JOKER
                            && c.getRank() != trumpInfo.getTrumpRank())
                        .collect(Collectors.toList());
                    if (candidates.isEmpty()) candidates = trumpCards;
                } else {
                    // 有分可争、最后出牌、或只有分牌可垫时 → 尝试用非特殊主牌赢墩
                    List<Card> nonSpecialTrumps = trumpCards.stream()
                        .filter(c -> !easyAI.isSpecialTrump(c, trumpInfo))
                        .toList();
                    candidates = nonSpecialTrumps.isEmpty() ? trumpCards : nonSpecialTrumps;
                }
                // Play minimum trump that can win
                int currentWinStrength = getCurrentWinningStrength(engine);
                Card bestTrump = null;
                for (Card card : candidates) {
                    int strength = trumpInfo.getCardStrength(card);
                    if (strength > currentWinStrength) {
                        if (bestTrump == null || strength < trumpInfo.getCardStrength(bestTrump)) {
                            bestTrump = card;
                        }
                    }
                }
                if (bestTrump != null) return bestTrump;
            }
        }

        // 队友赢时给非主牌分牌，避免浪费主牌
        if (partnerWinning) {
            if (!nonTrumpCards.isEmpty()) {
                return playPointsIfSafe(nonTrumpCards, trumpInfo);
            }
            return playPointsIfSafe(validCards, trumpInfo);
        }

        // 优先垫非主牌
        if (!nonTrumpCards.isEmpty()) {
            return easyAI.playLow(nonTrumpCards, trumpInfo);
        }
        return easyAI.playLow(validCards, trumpInfo);
    }

    private Card chooseSuitFollow(Player player, List<Card> suitCards, GameEngine engine) {
        TrumpInfo trumpInfo = engine.getTrumpInfo();
        boolean partnerWinning = easyAI.isPartnerWinning(player, engine);

        if (partnerWinning) {
            // 队友赢时，优先给分牌
            return easyAI.playPointsForPartner(suitCards, trumpInfo);
        }

        // 保守模式下：若队友尚未出牌且AI不是最后出牌，且手中有非分牌可选，
        // 出小牌保留大牌，让队友决定是否管上（"让队友接管"策略）
        int trickPoints = calculateCurrentTrickPoints(engine);
        boolean hasNonPointCard = suitCards.stream()
            .anyMatch(c -> c.getPoints() == 0 && !easyAI.isSpecialTrump(c, trumpInfo));
        if (!easyAI.isAggressive() && hasNonPointCard
                && !easyAI.hasPartnerPlayed(player, engine) && !easyAI.isLastToPlay(player, engine)) {
            return easyAI.playLow(suitCards, trumpInfo);
        }

        // 有分值得争，或手中只剩分牌时尝试压牌，保护特殊主牌（2/王/主牌级）
        // 冒险策略：即使本墩暂无分，也主动争墩夺取控制权
        // 队友已出牌时（到此队友必非赢家）AI 是本队最后防线，若墩面有可观分值（≥10 分），
        // 允许动用常主2/级牌等特殊主牌（大王除外）夺回主牌花色上的分。
        boolean grabTrumpPoints = trickPoints >= 10 && easyAI.hasPartnerPlayed(player, engine);
        if (trickPoints > 0 || !hasNonPointCard || easyAI.isAggressive()) {
            int currentWinStrength = getCurrentWinningStrength(engine);
            Card bestWinner = null;
            for (Card card : suitCards) {
                if (easyAI.isSpecialTrump(card, trumpInfo)
                        && (!grabTrumpPoints || card.getRank() == Rank.BIG_JOKER)) {
                    continue;
                }
                int strength = trumpInfo.getCardStrength(card);
                if (strength > currentWinStrength) {
                    if (bestWinner == null || strength < trumpInfo.getCardStrength(bestWinner)) {
                        bestWinner = card;
                    }
                }
            }
            if (bestWinner != null) return bestWinner;
        }

        // item 3：队友已出但未赢（对手正赢着本墩）、AI 为第 3 家（非最后一位）、
        // 且后续对手未被标记缺该花色时，若手中有该花色的"绝对赢张"(boss) 能压过当前赢牌，
        // 则盖上去把本墩锁定下来，避免出小牌后被最后一位对手用 10/K 等大牌赢墩得分
        // （即"副牌前两家出小牌、第 3 家不盖、第 4 家出大牌得分"的修复）。
        if (!easyAI.isAggressive()
                && easyAI.hasPartnerPlayed(player, engine)
                && !easyAI.isLastToPlay(player, engine)) {
            Card leadCard = engine.getCurrentTrick()[engine.getCurrentTrickLeader()];
            Suit leadSuit = trumpInfo.getEffectiveSuit(leadCard);
            if (leadSuit != null && !isSubsequentOpponentVoid(player, engine, leadSuit)) {
                int currentWinStrength = getCurrentWinningStrength(engine);
                Card bossCover = null;
                for (Card card : suitCards) {
                    // 不动用特殊主牌（王/2/级牌）盖副牌，省作兜底
                    if (easyAI.isSpecialTrump(card, trumpInfo)) {
                        continue;
                    }
                    int strength = trumpInfo.getCardStrength(card);
                    if (strength > currentWinStrength
                            && isBossCard(player, card, leadSuit, trumpInfo)) {
                        // 选能赢的最小 boss，省下更大的牌
                        if (bossCover == null || strength < trumpInfo.getCardStrength(bossCover)) {
                            bossCover = card;
                        }
                    }
                }
                if (bossCover != null) return bossCover;
            }
        }

        // 无分或赢不了，出最小（保护特殊主牌）
        return easyAI.playLow(suitCards, trumpInfo);
    }

    private int getCurrentWinningStrength(GameEngine engine) {
        TrumpInfo trumpInfo = engine.getTrumpInfo();
        Card[] trick = engine.getCurrentTrick();
        int leader = engine.getCurrentTrickLeader();
        Card leadCard = trick[leader];
        Suit leadSuit = trumpInfo.getEffectiveSuit(leadCard);
        PlayType trickPlayType = engine.getCurrentTrickPlayType();

        int highestStrength = -1;
        // 从领出者开始按出牌顺序遍历，确保同牌力时先出者赢
        for (int offset = 0; offset < 4; offset++) {
            int i = (leader + offset) % 4;
            Card card = trick[i];
            if (card == null) continue;

            // For BANG/GUNZI, only valid matching plays can compete
            if (trickPlayType == PlayType.BANG || trickPlayType == PlayType.GUNZI) {
                List<Card>[] trickCards = engine.getCurrentTrickCards();
                PlayType playType = engine.determinePlayType(trickCards[i]);
                if (playType != trickPlayType) continue;
            }

            Suit cardSuit = trumpInfo.getEffectiveSuit(card);
            int strength = trumpInfo.getCardStrength(card);
            boolean canCompete = trumpInfo.isTrump(card) || cardSuit == leadSuit;
            if (canCompete && strength > highestStrength) {
                highestStrength = strength;
            }
        }
        return highestStrength;
    }

    private int calculateCurrentTrickPoints(GameEngine engine) {
        int points = 0;
        List<Card>[] trickCards = engine.getCurrentTrickCards();
        for (int i = 0; i < 4; i++) {
            if (trickCards[i] != null) {
                for (Card card : trickCards[i]) {
                    points += card.getPoints();
                }
            }
        }
        return points;
    }

    private Card playPointsIfSafe(List<Card> cards, TrumpInfo trumpInfo) {
        // When partner is winning, dump point cards (5s first, then 10/K)
        for (Card card : cards) {
            if (card.getRank() == Rank.FIVE) return card;
        }
        for (Card card : cards) {
            if (card.getPoints() > 0) return card;
        }
        return easyAI.playLow(cards, trumpInfo);
    }

    public CardTracker getCardTracker() {
        return cardTracker;
    }

    /**
     * 检查后续未出牌的对手是否也缺该花色。
     * 如果对手缺门，他们也会用主牌毙，所以需要选更大的主牌。
     */
    private boolean isSubsequentOpponentVoid(Player player, GameEngine engine, Suit leadSuit) {
        if (leadSuit == null) return false;
        int leader = engine.getCurrentTrickLeader();
        Player[] allPlayers = engine.getPlayers();
        // 找到当前玩家在出牌顺序中的位置
        int myPosition = -1;
        for (int i = 0; i < 4; i++) {
            if ((leader + i) % 4 == player.getId()) {
                myPosition = i;
                break;
            }
        }
        // 检查后续未出牌的对手
        for (int j = myPosition + 1; j < 4; j++) {
            int futureIdx = (leader + j) % 4;
            if (allPlayers[futureIdx].getTeam() != player.getTeam()) {
                if (cardTracker.isVoid(futureIdx, leadSuit)) {
                    return true;
                }
            }
        }
        return false;
    }
}

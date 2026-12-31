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
import com.tlcsdm.game.daliandagunzifx.model.Rank;
import com.tlcsdm.game.daliandagunzifx.model.PlayType;
import com.tlcsdm.game.daliandagunzifx.model.Suit;

import java.util.*;
import java.util.stream.Collectors;

public class EasyAI implements AIStrategy {

    // 小掉主策略的强度上限：低于此值的主牌视为"小主"（排除2/主牌级/王牌）
    private static final int SMALL_TRUMP_THRESHOLD = 950;
    // 小掉主属残局清主战术：仅当手牌数不超过此阈值（进入残局）才主动领出小主棒子/滚子。
    // 开局/中局手牌多时甩小主，会被对手大主（2/级牌/王）管上并垫入 10/K 分牌，反而送分失控，故不主动领出。
    protected static final int SMALL_TRUMP_LEAD_MAX_HAND = 10;
    // 排序优先级偏移：特殊主牌/分牌排到最后
    protected static final int SORT_PRIORITY_OFFSET = 10000;
    // 分牌排序惩罚偏移：使分牌排在普通牌之后、特殊主牌之前，
    // 用于队友未赢时避免出分牌（5/10/K）给对手送分
    protected static final int POINT_CARD_PENALTY_OFFSET = SORT_PRIORITY_OFFSET / 2;
    // 短套判断阈值：花色牌数 ≤ 此值视为短套
    protected static final int SHORT_SUIT_THRESHOLD = 2;
    // 用主牌管上的最低分值门槛：当前墩分值达到此值以上才考虑用主牌棒子/滚子管上
    protected static final int MIN_POINTS_FOR_TRUMP_OVERRIDE = 10;

    // 冒险出牌策略开关：开启后 AI 会在不确定牌是否最大时主动争墩、用主牌毙分（赌博心理）。
    // 默认关闭，保持稳健保守的出牌风格；游戏层面通过 AppConfig 默认开启冒险模式。
    protected boolean aggressive = false;

    @Override
    public void setAggressive(boolean aggressive) {
        this.aggressive = aggressive;
    }

    public boolean isAggressive() {
        return aggressive;
    }

    @Override
    public Suit chooseTrumpSuit(Player player, Rank trumpRank, int minRequired) {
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
        int bestTotal = 0;
        for (Map.Entry<Suit, Integer> entry : trumpRankCounts.entrySet()) {
            if (entry.getValue() >= minRequired) {
                int total = suitCounts.getOrDefault(entry.getKey(), 0);
                if (total > bestTotal) {
                    bestTotal = total;
                    bestSuit = entry.getKey();
                }
            }
        }
        return bestSuit;
    }

    @Override
    public List<Card> chooseKittyCards(Player player, List<Card> kitty, TrumpInfo trumpInfo) {
        List<Card> hand = new ArrayList<>(player.getHand());
        // Sort by keep priority ascending: lowest priority cards are discarded first
        hand.sort(Comparator.comparingInt(c -> getKeepPriority(c, trumpInfo)));
        return KittyHelper.selectKitty(hand, trumpInfo);
    }

    private int getKeepPriority(Card card, TrumpInfo trumpInfo) {
        if (trumpInfo.isTrump(card)) return 100 + trumpInfo.getCardStrength(card);
        // A是最大的非主牌，应该保留
        if (card.getRank() == Rank.ACE) return 80;
        if (card.getPoints() > 0) return 50 + card.getPoints();
        return card.getRank().getValue();
    }

    @Override
    public Card chooseCard(Player player, GameEngine engine) {
        List<Card> validCards = getValidCards(player, engine);

        if (engine.getTrickCardsPlayed() == 0) {
            return chooseLead(player, validCards, engine.getTrumpInfo());
        }
        return chooseFollow(player, validCards, engine);
    }

    @Override
    public List<Card> chooseCards(Player player, GameEngine engine) {
        PlayType trickType = engine.getCurrentTrickPlayType();
        if (trickType == null) {
            // 领出时考虑主动出对子(棒子)或滚子
            List<Card> leadMulti = chooseLeadMulti(player, engine);
            if (leadMulti != null) {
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
        return chooseMultiCards(player, engine, requiredCount);
    }

    /**
     * 领出时检查是否有适合打出的对子(棒子)或滚子。
     * 策略：
     * 1. 优先出强副牌 A 的棒子/滚子（非分、牌力最高，成组后几乎必赢，任何时候领出都安全）
     * 2. 仅在残局（手牌数 ≤ {@link #SMALL_TRUMP_LEAD_MAX_HAND}）才兑现强分牌 K 的棒子/滚子
     *    （成组同样极难被压，但 K 是分牌，残局对手主牌多半已出时领出才安全）与小掉主（出小主牌
     *    的棒子/滚子清理弱主）；开局/中局手牌多时不主动甩出，避免被对手大主管上并垫入分牌
     * 3. 不出弱副牌的棒子/滚子，避免浪费多张牌却赢不了
     */
    protected List<Card> chooseLeadMulti(Player player, GameEngine engine) {
        TrumpInfo trumpInfo = engine.getTrumpInfo();
        List<Card> hand = player.getHand();

        // 按花色+点数分组，找出相同花色+点数的牌
        Map<String, List<Card>> groups = new java.util.LinkedHashMap<>();
        for (Card card : hand) {
            String key = (card.getSuit() == null ? "JOKER" : card.getSuit().name()) + "_" + card.getRank().name();
            groups.computeIfAbsent(key, k -> new ArrayList<>()).add(card);
        }

        // 候选：强副牌棒子/滚子（A：非分、牌力最高，成组后极难被压，任何时候领出都安全）
        List<Card> bestStrongGunzi = null;
        int bestStrongGunziStrength = -1;
        List<Card> bestStrongBang = null;
        int bestStrongBangStrength = -1;

        // 候选：强分牌棒子/滚子（K：成组后同样极难被压，但 K 是分牌(10分)，仅残局（手牌少、
        // 对手主牌多半已出）才主动领出以兑现，避免开局/中局被对手主牌管上倒送 20 分。
        // 修复"手里有棒K/滚K 却被拆成单张逐张领出"的问题。
        List<Card> bestStrongPointGunzi = null;
        int bestStrongPointGunziStrength = -1;
        List<Card> bestStrongPointBang = null;
        int bestStrongPointBangStrength = -1;

        // 候选：小主棒子/滚子（小掉主策略，越小越好）
        List<Card> bestSmallTrumpGunzi = null;
        int bestSmallTrumpGunziStrength = Integer.MAX_VALUE;
        List<Card> bestSmallTrumpBang = null;
        int bestSmallTrumpBangStrength = Integer.MAX_VALUE;

        for (List<Card> group : groups.values()) {
            Card sample = group.get(0);
            int strength = trumpInfo.getCardStrength(sample);
            boolean isTrump = trumpInfo.isTrump(sample);
            Rank rank = sample.getRank();

            if (group.size() >= 3) {
                List<Card> gunzi = group.subList(0, 3);
                if (engine.determinePlayType(gunzi) == PlayType.GUNZI) {
                    if (!isTrump && rank == Rank.ACE) {
                        // 强副牌滚子（A 非分、牌力最高，很可能赢墩）
                        if (bestStrongGunzi == null || strength > bestStrongGunziStrength) {
                            bestStrongGunzi = new ArrayList<>(gunzi);
                            bestStrongGunziStrength = strength;
                        }
                    } else if (!isTrump && rank == Rank.KING) {
                        // 强分牌滚子（滚K：成组极难被压，但仅残局兑现）
                        if (bestStrongPointGunzi == null || strength > bestStrongPointGunziStrength) {
                            bestStrongPointGunzi = new ArrayList<>(gunzi);
                            bestStrongPointGunziStrength = strength;
                        }
                    } else if (isTrump && strength < SMALL_TRUMP_THRESHOLD) {
                        // 小主滚子（非2/非主牌级/非王的主牌，用于小掉主）
                        if (bestSmallTrumpGunzi == null || strength < bestSmallTrumpGunziStrength) {
                            bestSmallTrumpGunzi = new ArrayList<>(gunzi);
                            bestSmallTrumpGunziStrength = strength;
                        }
                    }
                }
            }
            if (group.size() >= 2) {
                List<Card> bang = group.subList(0, 2);
                if (engine.determinePlayType(bang) == PlayType.BANG) {
                    if (!isTrump && rank == Rank.ACE) {
                        // 强副牌棒子（A 非分、牌力最高，很可能赢墩）
                        if (bestStrongBang == null || strength > bestStrongBangStrength) {
                            bestStrongBang = new ArrayList<>(bang);
                            bestStrongBangStrength = strength;
                        }
                    } else if (!isTrump && rank == Rank.KING) {
                        // 强分牌棒子（棒K：成组极难被压，但仅残局兑现）
                        if (bestStrongPointBang == null || strength > bestStrongPointBangStrength) {
                            bestStrongPointBang = new ArrayList<>(bang);
                            bestStrongPointBangStrength = strength;
                        }
                    } else if (isTrump && strength < SMALL_TRUMP_THRESHOLD) {
                        // 小主棒子（用于小掉主）
                        if (bestSmallTrumpBang == null || strength < bestSmallTrumpBangStrength) {
                            bestSmallTrumpBang = new ArrayList<>(bang);
                            bestSmallTrumpBangStrength = strength;
                        }
                    }
                }
            }
        }

        // 优先出强副牌滚子（A 很可能赢墩且不送分）
        if (bestStrongGunzi != null && engine.isValidPlay(player.getId(), bestStrongGunzi)) {
            return bestStrongGunzi;
        }
        // 然后是强副牌棒子（A）
        if (bestStrongBang != null && engine.isValidPlay(player.getId(), bestStrongBang)) {
            return bestStrongBang;
        }
        // 残局策略（手牌少、对手主牌多半已出）：先兑现强分牌棒/滚（K，成组几乎必赢、整组领出远胜拆单张），
        // 再考虑小掉主清理弱主；开局/中局手牌多时一律不走，避免被对手大主管上垫分。
        if (hand.size() <= SMALL_TRUMP_LEAD_MAX_HAND) {
            if (bestStrongPointGunzi != null && engine.isValidPlay(player.getId(), bestStrongPointGunzi)) {
                return bestStrongPointGunzi;
            }
            if (bestStrongPointBang != null && engine.isValidPlay(player.getId(), bestStrongPointBang)) {
                return bestStrongPointBang;
            }
            if (bestSmallTrumpGunzi != null && engine.isValidPlay(player.getId(), bestSmallTrumpGunzi)) {
                return bestSmallTrumpGunzi;
            }
            if (bestSmallTrumpBang != null && engine.isValidPlay(player.getId(), bestSmallTrumpBang)) {
                return bestSmallTrumpBang;
            }
        }
        return null;
    }

    protected List<Card> chooseMultiCards(Player player, GameEngine engine, int requiredCount) {
        TrumpInfo trumpInfo = engine.getTrumpInfo();
        Card leadCard = engine.getCurrentTrick()[engine.getCurrentTrickLeader()];
        Suit leadSuit = trumpInfo.getEffectiveSuit(leadCard);

        List<Card> suitCards = new ArrayList<>();
        List<Card> otherNonTrump = new ArrayList<>();
        List<Card> otherTrump = new ArrayList<>();
        for (Card card : player.getHand()) {
            if (trumpInfo.getEffectiveSuit(card) == leadSuit) {
                suitCards.add(card);
            } else if (trumpInfo.isTrump(card)) {
                otherTrump.add(card);
            } else {
                otherNonTrump.add(card);
            }
        }

        // 大王优化：主牌墩中大王已赢（强度 1000），跟牌时不再浪费另一张大王。
        // 若手中有非大王的主牌可选，则将大王排除在候选之外。
        if (leadSuit == null && getCurrentTrickWinnerStrength(engine) >= 1000) {
            List<Card> nonBigJoker = suitCards.stream()
                .filter(c -> c.getRank() != Rank.BIG_JOKER)
                .collect(Collectors.toList());
            if (!nonBigJoker.isEmpty()) {
                suitCards = nonBigJoker;
            }
        }

        // 棒子/滚子跟牌规则：仅死棒模式下管不上时需按"保持牌组完整"原则出牌
        // (有同花色滚子必须出滚子；无滚子但有对子必须出对子或对子+单张)。
        // 活棒模式（默认）下不强制保持牌组，管不上时改为打出几张最小的散牌，
        // 避免把成对/成组的大牌白白丢掉。
        PlayType leadType = engine.getCurrentTrickPlayType();
        if (!engine.isLiveBang()
            && (leadType == PlayType.BANG || leadType == PlayType.GUNZI)
            && suitCards.size() >= requiredCount) {
            List<Card> matchingGroup = buildSuitFollow(suitCards, leadType, trumpInfo);
            if (matchingGroup != null) {
                return matchingGroup;
            }
        }

        boolean partnerWinning = isPartnerWinning(player, engine);

        // Sort suit cards: play weakest first, but preserve special trump
        // 队友没赢时额外避免出分牌（5/10/K），防止给对方送分
        suitCards.sort(Comparator.comparingInt(c -> {
            int strength = trumpInfo.getCardStrength(c);
            if (isSpecialTrump(c, trumpInfo)) return strength + SORT_PRIORITY_OFFSET;
            if (!partnerWinning && c.getPoints() > 0) return strength + POINT_CARD_PENALTY_OFFSET;
            return strength;
        }));
        // Sort non-trump cards: play weakest non-point first, 保留A（非常有价值的单出牌）
        otherNonTrump.sort(Comparator.comparingInt(c -> {
            int base = trumpInfo.getCardStrength(c);
            if (c.getPoints() > 0) return base + SORT_PRIORITY_OFFSET;
            if (c.getRank() == Rank.ACE) return base + POINT_CARD_PENALTY_OFFSET;
            return base;
        }));
        // Sort trump cards: weakest first, special trumps last
        otherTrump.sort(Comparator.comparingInt(c -> {
            int strength = trumpInfo.getCardStrength(c);
            if (isSpecialTrump(c, trumpInfo)) return strength + SORT_PRIORITY_OFFSET;
            return strength;
        }));

        List<Card> result = new ArrayList<>();
        // Play suit cards first (required by rules)
        for (Card card : suitCards) {
            if (result.size() >= requiredCount) break;
            result.add(card);
        }
        // Fill with other cards if not enough suit cards
        if (result.size() < requiredCount) {
            int remaining = requiredCount - result.size();
            if (partnerWinning) {
                // 队友赢时给分牌，但优先非主牌，避免浪费主牌
                otherNonTrump.sort(Comparator.comparingInt((Card c) -> c.getPoints()).reversed()
                    .thenComparingInt(trumpInfo::getCardStrength));
                for (Card card : otherNonTrump) {
                    if (result.size() >= requiredCount) break;
                    result.add(card);
                }
                // 非主牌不够时再用主牌
                for (Card card : otherTrump) {
                    if (result.size() >= requiredCount) break;
                    result.add(card);
                }
            } else {
                // 队友没赢，尝试用主牌管上（需要能组成完整的棒子/滚子才有意义）
                List<Card> winningTrumpGroup = findWinningTrumpGroup(
                    otherTrump, engine, remaining, trumpInfo);
                if (winningTrumpGroup != null) {
                    result.addAll(winningTrumpGroup);
                } else {
                    // 无法用主牌管上，优先垫非主牌（避免浪费主牌）
                    for (Card card : otherNonTrump) {
                        if (result.size() >= requiredCount) break;
                        result.add(card);
                    }
                    // 非主牌不够时才用主牌（被迫出牌，不是为了管上）
                    for (Card card : otherTrump) {
                        if (result.size() >= requiredCount) break;
                        result.add(card);
                    }
                }
            }
        }
        return result;
    }

    /**
     * 在主牌中查找能赢墩的棒子/滚子组合。
     * 只有当能组成完整的棒子(2张)/滚子(3张)并能管上当前赢家时才返回，
     * 否则返回null表示不值得用主牌。
     *
     * @param trumpCards    可用的主牌列表
     * @param engine        当前游戏引擎（用于获取当前墩信息）
     * @param requiredCount 需要的牌数（2=棒子，3=滚子）
     * @param trumpInfo     主牌信息
     * @return 能赢墩的主牌组合，或null表示无法组成赢墩的组合（此时调用方应垫非主牌）
     */
    protected List<Card> findWinningTrumpGroup(List<Card> trumpCards, GameEngine engine,
                                               int requiredCount, TrumpInfo trumpInfo) {
        if (trumpCards.size() < requiredCount) return null;

        int currentWinStrength = getCurrentTrickWinnerStrength(engine);
        int trickPoints = calculateCurrentTrickPoints(engine);
        if (trickPoints < MIN_POINTS_FOR_TRUMP_OVERRIDE) return null;

        // 按花色+点数分组，找出能组成棒子/滚子的主牌
        Map<String, List<Card>> groups = new java.util.LinkedHashMap<>();
        for (Card card : trumpCards) {
            String key = (card.getSuit() == null ? "JOKER" : card.getSuit().name())
                + "_" + card.getRank().name();
            groups.computeIfAbsent(key, k -> new ArrayList<>()).add(card);
        }

        List<Card> bestGroup = null;
        int bestStrength = Integer.MAX_VALUE;
        for (List<Card> group : groups.values()) {
            if (group.size() < requiredCount) continue;
            List<Card> candidate = group.subList(0, requiredCount);
            Card sample = candidate.get(0);
            // 跳过特殊主牌（2/王/主牌级），这些牌价值过高不应轻易用于管棒子/滚子
            if (isSpecialTrump(sample, trumpInfo)) continue;
            int strength = trumpInfo.getCardStrength(sample);
            if (strength > currentWinStrength && strength < bestStrength) {
                bestStrength = strength;
                bestGroup = new ArrayList<>(candidate);
            }
        }
        return bestGroup;
    }

    /**
     * 在花色牌中查找最弱的棒子/滚子组合。
     * 用于跟牌时必须出棒子/滚子的场景（出棒子时有同花色棒子必须出棒子）。
     * 优先选择非特殊主牌的最弱组合。
     *
     * @param suitCards 同花色的手牌列表
     * @param type      需要匹配的牌型（BANG或GUNZI）
     * @param trumpInfo 主牌信息
     * @return 最弱的匹配组合，或null表示手中没有该牌型
     */
    protected List<Card> findWeakestGroup(List<Card> suitCards, PlayType type, TrumpInfo trumpInfo) {
        int count = type == PlayType.GUNZI ? 3 : 2;
        Map<String, List<Card>> groups = new java.util.LinkedHashMap<>();
        for (Card card : suitCards) {
            String key = (card.getSuit() == null ? "NULL" : card.getSuit().name())
                + "_" + card.getRank().name();
            groups.computeIfAbsent(key, k -> new ArrayList<>()).add(card);
        }

        List<Card> bestGroup = null;
        int bestPriority = Integer.MAX_VALUE;
        for (List<Card> group : groups.values()) {
            if (group.size() < count) continue;
            Card sample = group.get(0);
            int strength = trumpInfo.getCardStrength(sample);
            int priority = isSpecialTrump(sample, trumpInfo) ? strength + SORT_PRIORITY_OFFSET : strength;
            if (priority < bestPriority) {
                bestPriority = priority;
                bestGroup = new ArrayList<>(group.subList(0, count));
            }
        }
        return bestGroup;
    }

    /**
     * 当同花色手牌足够跟出领出张数时，构造一个符合"保持牌组完整"规则的最弱跟牌组合。
     * 用于领出棒子/滚子时的跟牌：
     * <ul>
     *   <li>领出滚子(3张)：有同花色滚子必须出滚子；无滚子但有对子时出对子+单张；否则出3张单牌。</li>
     *   <li>领出棒子(2张)：有同花色对子必须出对子；否则出2张单牌。</li>
     * </ul>
     * 选择时优先打出最弱的牌，并保留特殊主牌。
     *
     * @param suitCards     同花色（含主牌时为主牌）手牌，数量不少于领出张数
     * @param leadType      领出牌型（BANG 或 GUNZI）
     * @param trumpInfo     主牌信息
     * @return 必须保持完整的牌组组合；若无强制组合（散牌情形）则返回 null，交由调用方处理
     */
    protected List<Card> buildSuitFollow(List<Card> suitCards, PlayType leadType,
                                         TrumpInfo trumpInfo) {
        if (leadType == PlayType.GUNZI) {
            List<Card> triple = findWeakestGroup(suitCards, PlayType.GUNZI, trumpInfo);
            if (triple != null) {
                return triple;
            }
            List<Card> pair = findWeakestGroup(suitCards, PlayType.PAIR, trumpInfo);
            if (pair != null) {
                // 无滚子但有对子：必须保留对子，再补一张最弱单牌（避免送分/特殊主牌）
                List<Card> result = new ArrayList<>(pair);
                List<Card> remaining = new ArrayList<>(suitCards);
                remaining.removeAll(pair);
                remaining.sort(Comparator.comparingInt(c -> {
                    int strength = trumpInfo.getCardStrength(c);
                    if (isSpecialTrump(c, trumpInfo)) return strength + SORT_PRIORITY_OFFSET;
                    if (c.getPoints() > 0) return strength + POINT_CARD_PENALTY_OFFSET;
                    return strength;
                }));
                result.add(remaining.get(0));
                return result;
            }
            // 无对子无滚子：由调用方的常规逻辑处理散牌
            return null;
        }

        // 领出棒子(对子)：有同花色对子必须出对子，否则交由常规逻辑出散牌
        return findWeakestGroup(suitCards, PlayType.PAIR, trumpInfo);
    }

    protected Card chooseLead(Player player, List<Card> validCards, TrumpInfo trumpInfo) {
        // 领出策略：综合考虑花色强度、长短套和安全性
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

        // 1. 任何花色有A，优先安全领出
        for (Map.Entry<Suit, List<Card>> entry : suitCards.entrySet()) {
            for (Card card : entry.getValue()) {
                if (card.getRank() == Rank.ACE) return card;
            }
        }

        // 冒险策略：不确定牌是否最大时主动领出最大的非分副牌争夺控制权（赌它够大），
        // 而非保守地垫小牌掉主。若无非分副牌可领则回退到常规保守逻辑。
        if (aggressive) {
            Card gamble = chooseAggressiveLead(suitCards, trumpInfo);
            if (gamble != null) return gamble;
        }

        // 2. 考虑出短套副牌（1-2张），制造缺门以便后续用主牌杀分
        Suit shortSuit = null;
        int shortSize = Integer.MAX_VALUE;
        for (Map.Entry<Suit, List<Card>> entry : suitCards.entrySet()) {
            int size = entry.getValue().size();
            if (size <= SHORT_SUIT_THRESHOLD && size < shortSize) {
                // 短套中有非分牌才考虑
                boolean hasNonPoint = entry.getValue().stream().anyMatch(c -> c.getPoints() == 0);
                if (hasNonPoint) {
                    shortSize = size;
                    shortSuit = entry.getKey();
                }
            }
        }
        if (shortSuit != null) {
            List<Card> cards = suitCards.get(shortSuit);
            Optional<Card> nonPointLead = cards.stream()
                .filter(c -> c.getPoints() == 0)
                .min(Comparator.comparingInt(trumpInfo::getCardStrength));
            if (nonPointLead.isPresent()) return nonPointLead.get();
        }

        // 3. 从最长的副牌花色领出（保持控制力）
        Suit bestSuit = null;
        int bestCount = 0;
        for (Map.Entry<Suit, List<Card>> entry : suitCards.entrySet()) {
            if (entry.getValue().size() > bestCount) {
                bestCount = entry.getValue().size();
                bestSuit = entry.getKey();
            }
        }

        if (bestSuit != null) {
            List<Card> cards = suitCards.get(bestSuit);
            // 优先选非分牌(避免主动送10/K/5)
            Optional<Card> nonPointLead = cards.stream()
                .filter(c -> c.getPoints() == 0)
                .max(Comparator.comparingInt(trumpInfo::getCardStrength));
            if (nonPointLead.isPresent()) return nonPointLead.get();
            // 只有分牌时，出最大的（最有可能赢回来）
            return cards.stream()
                .max(Comparator.comparingInt(trumpInfo::getCardStrength))
                .orElse(validCards.get(0));
        }

        // 只剩主牌，优先出非特殊的小主牌：避免送分、不拆棒子/滚子，再省下大主牌控场
        List<Card> nonSpecialTrump = trumpCards.stream()
            .filter(c -> !isSpecialTrump(c, trumpInfo))
            .collect(Collectors.toList());
        if (!nonSpecialTrump.isEmpty()) {
            return nonSpecialTrump.stream()
                .min(leadTrumpComparator(player.getHand(), trumpInfo))
                .orElse(nonSpecialTrump.get(0));
        }
        return validCards.stream()
            .min(Comparator.comparingInt(trumpInfo::getCardStrength))
            .orElse(validCards.get(0));
    }

    /**
     * 冒险领出：从所有副牌（非主牌）中选出牌力最大的非分牌主动领出，
     * 赌它足够大以赢得本墩、夺取控制权。无非分副牌可领时返回 null，交由调用方回退。
     *
     * @param suitCards 按副牌花色分组的手牌（不含主牌）
     * @param trumpInfo 主牌信息
     * @return 冒险领出的牌；无合适牌时返回 null
     */
    protected Card chooseAggressiveLead(Map<Suit, List<Card>> suitCards, TrumpInfo trumpInfo) {
        Card best = null;
        for (List<Card> cards : suitCards.values()) {
            for (Card card : cards) {
                if (card.getPoints() != 0) continue;
                if (best == null
                    || trumpInfo.getCardStrength(card) > trumpInfo.getCardStrength(best)) {
                    best = card;
                }
            }
        }
        return best;
    }

    protected Card chooseFollow(Player player, List<Card> validCards, GameEngine engine) {
        TrumpInfo trumpInfo = engine.getTrumpInfo();
        Card leadCard = engine.getCurrentTrick()[engine.getCurrentTrickLeader()];
        Suit leadSuit = trumpInfo.getEffectiveSuit(leadCard);

        List<Card> suitCards = new ArrayList<>();
        List<Card> trumpCards = new ArrayList<>();

        for (Card card : validCards) {
            Suit effective = trumpInfo.getEffectiveSuit(card);
            if (effective == leadSuit) {
                suitCards.add(card);
            } else if (trumpInfo.isTrump(card)) {
                trumpCards.add(card);
            }
        }

        // 大王优化：主牌墩中大王已赢（强度 1000），跟牌时不再浪费另一张大王。
        // 若手中有非大王的主牌可选，则将大王排除在候选之外；若只剩大王则别无选择。
        if (leadSuit == null && getCurrentTrickWinnerStrength(engine) >= 1000) {
            List<Card> nonBigJoker = suitCards.stream()
                .filter(c -> c.getRank() != Rank.BIG_JOKER)
                .collect(Collectors.toList());
            if (!nonBigJoker.isEmpty()) {
                suitCards = nonBigJoker;
            }
        }

        // 必须跟花色
        if (!suitCards.isEmpty()) {
            boolean partnerWinning = isPartnerWinning(player, engine);
            if (partnerWinning) {
                // 队友赢时，优先给分牌
                return playPointsForPartner(suitCards, trumpInfo);
            }
            // 保守模式下：若队友尚未出牌且AI不是最后出牌，且手中有非分牌可选，
            // 出小牌保留大牌，让队友决定是否管上（"让队友接管"策略）
            int trickPoints = calculateCurrentTrickPoints(engine);
            boolean hasNonPointCard = suitCards.stream()
                .anyMatch(c -> c.getPoints() == 0 && !isSpecialTrump(c, trumpInfo));
            // 队友已出牌时（到此队友必非本墩赢家），说明对手正赢着本墩、AI 是本队最后一道防线；
            // 若墩面有可观分值（棒10/K 级别，≥10 分），允许动用常主2/级牌等特殊主牌（大王除外，留作兜底）
            // 把分夺回来，不白送对手在主牌花色上得分 —— 修复对主牌花色的分(5/10/K)不敏感、
            // 未意识到 2 及以上能管上主牌花色的问题。
            boolean grabTrumpPoints = trickPoints >= 10 && hasPartnerPlayed(player, engine);
            if (!aggressive && hasNonPointCard
                    && !hasPartnerPlayed(player, engine) && !isLastToPlay(player, engine)) {
                return playLow(suitCards, trumpInfo);
            }
            // 队友已出牌但未赢，或AI为最后出牌：看看这墩是否有分值得争，或者是否被迫出分牌
            // 冒险策略：即使本墩暂无分，也主动争墩夺取控制权（赌自己的牌够大）
            if (trickPoints > 0 || !hasNonPointCard || aggressive) {
                // 有分可争，或手中只剩分牌（避免白送对方分数）→ 尝试赢墩
                int currentWinStrength = getCurrentTrickWinnerStrength(engine);
                Card bestWinner = null;
                for (Card card : suitCards) {
                    // 通常保护特殊主牌不轻易跟出；但作为最后防线夺分（grabTrumpPoints）时放行（大王仍保留）
                    if (isSpecialTrump(card, trumpInfo)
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
            // 无分或赢不了，出最小（保护特殊主牌）
            return playLow(suitCards, trumpInfo);
        }

        // 没有该花色可跟
        List<Card> nonTrumpCards = validCards.stream()
            .filter(c -> !trumpInfo.isTrump(c))
            .collect(Collectors.toList());
        boolean partnerWinning = isPartnerWinning(player, engine);

        if (partnerWinning) {
            // 队友赢时，优先垫非主牌分牌，避免浪费主牌
            if (!nonTrumpCards.isEmpty()) {
                return playPointsForPartner(nonTrumpCards, trumpInfo);
            }
            return playPointsForPartner(validCards, trumpInfo);
        }

        // 队友没赢，考虑是否值得用主牌
        int trickPoints = calculateCurrentTrickPoints(engine);
        // 冒险策略：本墩有分时主动用非特殊主牌毙掉，抢分而非保守垫牌掉分
        if (aggressive && trickPoints > 0 && !trumpCards.isEmpty()) {
            int currentWinStrength = getCurrentTrickWinnerStrength(engine);
            Optional<Card> ruff = trumpCards.stream()
                .filter(c -> !isSpecialTrump(c, trumpInfo))
                .filter(c -> trumpInfo.getCardStrength(c) > currentWinStrength)
                .min(Comparator.comparingInt(trumpInfo::getCardStrength));
            if (ruff.isPresent()) {
                return ruff.get();
            }
        }
        // 检查是否有无分非主牌可以安全垫
        boolean hasNonPointNonTrump = nonTrumpCards.stream()
            .anyMatch(c -> c.getPoints() == 0 && !isSpecialTrump(c, trumpInfo));
        // item 3：对手正赢着本墩且墩面有分时，若 AI 必定夺墩（本墩最后一位出牌），
        // 或 AI 是本队最后一道防线（队友已出且未赢着本墩）且墩面分值可观(≥10)，
        // 则主动用主牌管上夺分，而不是跑别的花色把分白送给对手。
        boolean lastToPlay = isLastToPlay(player, engine);
        boolean lastDefender = hasPartnerPlayed(player, engine);
        boolean worthRuff = trickPoints > 0 && (lastToPlay || (trickPoints >= 10 && lastDefender));
        if (!aggressive && worthRuff && !trumpCards.isEmpty()) {
            int currentWinStrength = getCurrentTrickWinnerStrength(engine);
            // 优先用最小的非特殊主牌管上；夺取高分墩(≥10)且为最后防线时，
            // 允许动用常主2/级牌(大王仍保留兜底)
            boolean allowSpecial = trickPoints >= 10 && lastDefender;
            Card ruff = null;
            for (Card card : trumpCards) {
                if (isSpecialTrump(card, trumpInfo)
                        && (!allowSpecial || card.getRank() == Rank.BIG_JOKER)) {
                    continue;
                }
                int strength = trumpInfo.getCardStrength(card);
                if (strength > currentWinStrength
                        && (ruff == null || strength < trumpInfo.getCardStrength(ruff))) {
                    ruff = card;
                }
            }
            if (ruff != null) {
                return ruff;
            }
        }
        if (hasNonPointNonTrump) {
            // 有无分非主牌可垫，安全垫牌
            return playLow(nonTrumpCards, trumpInfo);
        }
        // 只有分牌非主牌或无非主牌：尝试用非特殊主牌赢墩避免送分
        if (!trumpCards.isEmpty()) {
            int currentWinStrength = getCurrentTrickWinnerStrength(engine);
            List<Card> nonSpecialTrumps = trumpCards.stream()
                .filter(c -> !isSpecialTrump(c, trumpInfo))
                .toList();
            if (!nonSpecialTrumps.isEmpty()) {
                Optional<Card> winningTrump = nonSpecialTrumps.stream()
                    .filter(c -> trumpInfo.getCardStrength(c) > currentWinStrength)
                    .min(Comparator.comparingInt(trumpInfo::getCardStrength));
                if (winningTrump.isPresent()) {
                    return winningTrump.get();
                }
            }
        }
        // 垫非主牌（如果有的话）
        if (!nonTrumpCards.isEmpty()) {
            return playLow(nonTrumpCards, trumpInfo);
        }
        // 没有非主牌可垫时，分值够高才考虑用特殊主牌杀分
        if (!trumpCards.isEmpty() && trickPoints >= 15) {
            return playTrump(player, trumpCards, engine);
        }

        return playLow(validCards, trumpInfo);
    }

    protected int calculateCurrentTrickPoints(GameEngine engine) {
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

    protected Card playTrump(Player player, List<Card> trumpCards, GameEngine engine) {
        TrumpInfo trumpInfo = engine.getTrumpInfo();

        // If last player and team is winning, play low trump
        if (engine.getTrickCardsPlayed() == 3 && isTeamWinning(player, engine)) {
            return trumpCards.stream()
                .min(Comparator.comparingInt(trumpInfo::getCardStrength))
                .orElse(trumpCards.get(0));
        }
        // Play the minimum trump that can beat the current winning card
        int currentWinStrength = getCurrentTrickWinnerStrength(engine);
        Card bestTrump = null;
        for (Card card : trumpCards) {
            int strength = trumpInfo.getCardStrength(card);
            if (strength > currentWinStrength) {
                if (bestTrump == null || strength < trumpInfo.getCardStrength(bestTrump)) {
                    bestTrump = card;
                }
            }
        }
        if (bestTrump != null) return bestTrump;
        // Can't beat current winner, play lowest trump
        return trumpCards.stream()
            .min(Comparator.comparingInt(trumpInfo::getCardStrength))
            .orElse(trumpCards.get(0));
    }

    protected int getCurrentTrickWinnerStrength(GameEngine engine) {
        TrumpInfo trumpInfo = engine.getTrumpInfo();
        Card[] trick = engine.getCurrentTrick();
        int leader = engine.getCurrentTrickLeader();
        Card leadCard = trick[leader];
        Suit leadSuit = trumpInfo.getEffectiveSuit(leadCard);
        PlayType trickPlayType = engine.getCurrentTrickPlayType();

        int highestStrength = -1;
        // 从领出者开始按出牌顺序遍历，确保同牌力时先出者赢
        for (int offset = 0; offset < trick.length; offset++) {
            int i = (leader + offset) % 4;
            Card card = trick[i];
            if (card == null) continue;

            // For BANG/GUNZI, only valid matching plays can compete
            if (trickPlayType == PlayType.BANG || trickPlayType == PlayType.GUNZI) {
                List<Card>[] trickCards = engine.getCurrentTrickCards();
                PlayType playType = engine.determinePlayType(trickCards[i]);
                if (playType != trickPlayType) continue;
            }

            boolean canCompete = trumpInfo.isTrump(card)
                || trumpInfo.getEffectiveSuit(card) == leadSuit;
            if (canCompete) {
                highestStrength = Math.max(highestStrength, trumpInfo.getCardStrength(card));
            }
        }
        return highestStrength;
    }

    protected Card playLow(List<Card> cards, TrumpInfo trumpInfo) {
        // 优先出非分牌且非特殊主牌的最小牌
        List<Card> normalNonPoint = cards.stream()
            .filter(c -> c.getPoints() == 0 && !isSpecialTrump(c, trumpInfo))
            .collect(Collectors.toList());
        if (!normalNonPoint.isEmpty()) {
            return pickLowestKeepingGroups(normalNonPoint, trumpInfo);
        }
        // 没有普通牌时，优先出非特殊主牌
        List<Card> nonSpecial = cards.stream()
            .filter(c -> !isSpecialTrump(c, trumpInfo))
            .collect(Collectors.toList());
        if (!nonSpecial.isEmpty()) {
            return pickLowestKeepingGroups(nonSpecial, trumpInfo);
        }
        // 只剩特殊主牌时，出最小的
        return pickLowestKeepingGroups(cards, trumpInfo);
    }

    /**
     * 从候选牌中选出最小的一张，但在牌力相近时优先选"不成组的单张"，
     * 避免把棒子(对子)/滚子(三条)拆开来单出——符合"明明是棒牌不应拆开来出"的常规出牌思维。
     * 仅当候选里没有任何散张时，才被迫从棒子/滚子中拆出一张。
     */
    private Card pickLowestKeepingGroups(List<Card> candidates, TrumpInfo trumpInfo) {
        return candidates.stream()
            .min(Comparator
                .comparingInt((Card c) -> isPartOfGroup(c, candidates) ? 1 : 0)
                .thenComparingInt(trumpInfo::getCardStrength))
            .orElse(candidates.get(0));
    }

    /**
     * 队友赢时优先给分牌（5/10/K），让队友带走更多分数。
     * 优先出非特殊主牌的分值最高的牌（K/10 > 5），保留王牌、2、主牌级等高价值主牌。
     * 无分牌时出最小的非特殊主牌。
     */
    protected Card playPointsForPartner(List<Card> cards, TrumpInfo trumpInfo) {
        // 分离特殊主牌（王、2、主牌级）和普通牌
        List<Card> normalCards = new ArrayList<>();
        List<Card> specialTrumpCards = new ArrayList<>();
        for (Card c : cards) {
            if (isSpecialTrump(c, trumpInfo)) {
                specialTrumpCards.add(c);
            } else {
                normalCards.add(c);
            }
        }
        // 优先从普通牌中给分
        if (!normalCards.isEmpty()) {
            return normalCards.stream()
                .filter(c -> c.getPoints() > 0)
                .max(Comparator.comparingInt(Card::getPoints))
                .orElseGet(() -> normalCards.stream()
                    .min(Comparator.comparingInt(trumpInfo::getCardStrength))
                    .orElse(normalCards.get(0)));
        }
        // 只剩特殊主牌时，出最小的
        return specialTrumpCards.stream()
            .min(Comparator.comparingInt(trumpInfo::getCardStrength))
            .orElse(cards.get(0));
    }

    /**
     * 判断是否为高价值特殊主牌（王、2、主牌级），这些牌不应轻易丢弃。
     */
    protected boolean isSpecialTrump(Card card, TrumpInfo trumpInfo) {
        Rank rank = card.getRank();
        return rank == Rank.BIG_JOKER || rank == Rank.SMALL_JOKER
            || rank == Rank.TWO || rank == trumpInfo.getTrumpRank();
    }

    /**
     * 判断某张牌在手中是否属于棒子/滚子（同花色、同点数 ≥ 2 张）。
     * 领出单张时应尽量避免拆散这类牌组，保留成对/成组的打牌能力，
     * 符合"明明是棒牌不应拆开来出"的常规出牌思维。
     */
    protected boolean isPartOfGroup(Card card, List<Card> hand) {
        int count = 0;
        for (Card c : hand) {
            if (c.getRank() == card.getRank() && c.getSuit() == card.getSuit()) {
                count++;
            }
        }
        return count >= 2;
    }

    /**
     * 只剩主牌被迫领出单张时的取舍顺序：
     * 1. 优先非分牌（避免主动送出主牌花色的 5/10/K 分值）；
     * 2. 优先不拆散棒子/滚子的单张（保留成组打牌能力）；
     * 3. 再按牌力从小到大（省下大主牌控场）。
     */
    protected Comparator<Card> leadTrumpComparator(List<Card> hand, TrumpInfo trumpInfo) {
        return Comparator
            .comparingInt((Card c) -> c.getPoints() > 0 ? 1 : 0)
            .thenComparingInt(c -> isPartOfGroup(c, hand) ? 1 : 0)
            .thenComparingInt(trumpInfo::getCardStrength);
    }

    /**
     * 返回当前玩家的队友索引（基于4人游戏中0↔2、1↔3的固定对位关系）。
     */
    protected int getPartnerIndex(Player player) {
        return (player.getId() + 2) % 4;
    }

    /**
     * 判断队友是否已在本墩出牌。
     */
    protected boolean hasPartnerPlayed(Player player, GameEngine engine) {
        return engine.getCurrentTrick()[getPartnerIndex(player)] != null;
    }

    /**
     * 判断当前玩家是否是本墩最后出牌的人（其余三家均已出牌）。
     */
    protected boolean isLastToPlay(Player player, GameEngine engine) {
        Card[] trick = engine.getCurrentTrick();
        for (int i = 0; i < trick.length; i++) {
            if (i != player.getId() && trick[i] == null) {
                return false;
            }
        }
        return true;
    }

    protected boolean isPartnerWinning(Player player, GameEngine engine) {
        return getCurrentTrickWinner(engine) == getPartnerIndex(player);
    }

    protected boolean isTeamWinning(Player player, GameEngine engine) {
        int winnerIndex = getCurrentTrickWinner(engine);
        return winnerIndex == player.getId() || winnerIndex == getPartnerIndex(player);
    }

    protected int getCurrentTrickWinner(GameEngine engine) {
        TrumpInfo trumpInfo = engine.getTrumpInfo();
        Card[] trick = engine.getCurrentTrick();
        int leader = engine.getCurrentTrickLeader();
        Card leadCard = trick[leader];

        if (leadCard == null) return leader;

        Suit leadSuit = trumpInfo.getEffectiveSuit(leadCard);
        PlayType trickPlayType = engine.getCurrentTrickPlayType();
        int winnerIndex = leader;
        int highestStrength = -1;

        // 从领出者开始按出牌顺序遍历，确保同牌力时先出者赢
        for (int offset = 0; offset < trick.length; offset++) {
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
                winnerIndex = i;
            }
        }
        return winnerIndex;
    }

    protected List<Card> getValidCards(Player player, GameEngine engine) {
        List<Card> valid = new ArrayList<>();
        for (Card card : player.getHand()) {
            if (engine.isValidPlay(player.getId(), card)) {
                valid.add(card);
            }
        }
        return valid;
    }
}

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
package com.tlcsdm.game.daliandagunzifx.tracker;

import com.tlcsdm.game.daliandagunzifx.model.Card;
import com.tlcsdm.game.daliandagunzifx.model.Rank;
import com.tlcsdm.game.daliandagunzifx.model.Suit;

import java.util.*;
import java.util.stream.Collectors;

public class CardTracker {

    private final List<Card> allCards;
    private final Set<Card> playedCards;
    private final Map<Integer, Set<Suit>> playerVoidSuits;
    private final Map<Integer, List<Card>> playedByPlayer;

    public CardTracker() {
        allCards = buildFullDeck();
        playedCards = new HashSet<>();
        playerVoidSuits = new HashMap<>();
        playedByPlayer = new HashMap<>();
        for (int i = 0; i < 4; i++) {
            playerVoidSuits.put(i, new HashSet<>());
            playedByPlayer.put(i, new ArrayList<>());
        }
    }

    /**
     * 复制构造器：深拷贝全部可变状态（已出牌集合、各玩家缺门与已出牌历史）。
     * {@code allCards} 为构造后只读的完整牌堆，可安全共享引用。
     */
    private CardTracker(CardTracker other) {
        // allCards 构造后不再修改（仅读），快照间共享引用即可，省去 162 张牌的重建开销
        this.allCards = other.allCards;
        this.playedCards = new HashSet<>(other.playedCards);
        this.playerVoidSuits = new HashMap<>();
        for (Map.Entry<Integer, Set<Suit>> e : other.playerVoidSuits.entrySet()) {
            this.playerVoidSuits.put(e.getKey(), new HashSet<>(e.getValue()));
        }
        this.playedByPlayer = new HashMap<>();
        for (Map.Entry<Integer, List<Card>> e : other.playedByPlayer.entrySet()) {
            this.playedByPlayer.put(e.getKey(), new ArrayList<>(e.getValue()));
        }
    }

    /**
     * 返回一个与当前记牌器状态一致的独立副本。用于把公开记牌信息安全地交给
     * <strong>后台线程</strong>的 AI 决策：主线程持有的共享记牌器与后台使用的快照互不影响，
     * 从根本上消除「后台读、主线程 {@link #reset()}/{@link #cardPlayed}」的数据竞争（PERF-01/AI-01）。
     *
     * @return 深拷贝的记牌器快照
     */
    public CardTracker copy() {
        return new CardTracker(this);
    }

    private List<Card> buildFullDeck() {
        List<Card> cards = new ArrayList<>(162);
        int id = 0;
        for (int copy = 0; copy < 3; copy++) {
            for (Suit suit : Suit.values()) {
                for (Rank rank : Rank.values()) {
                    if (rank == Rank.SMALL_JOKER || rank == Rank.BIG_JOKER) continue;
                    cards.add(new Card(suit, rank, id++));
                }
            }
        }
        for (int i = 0; i < 3; i++) {
            cards.add(new Card(null, Rank.SMALL_JOKER, id++));
        }
        for (int i = 0; i < 3; i++) {
            cards.add(new Card(null, Rank.BIG_JOKER, id++));
        }
        return cards;
    }

    public void reset() {
        playedCards.clear();
        for (Set<Suit> suits : playerVoidSuits.values()) {
            suits.clear();
        }
        for (List<Card> cards : playedByPlayer.values()) {
            cards.clear();
        }
    }

    public void cardPlayed(Card card, int playerIndex) {
        // 全局集合对具体牌去重；按玩家历史仅在该牌首次被记录时追加，避免重复通知导致两者不一致
        boolean added = playedCards.add(card);
        if (added) {
            playedByPlayer.computeIfAbsent(playerIndex, k -> new ArrayList<>()).add(card);
        }
    }

    /**
     * 返回指定玩家至今已打出的全部牌（按出牌顺序）。用于对手建模的数据地基：
     * 据此可重建「某对手已出哪些牌」，作为后续「对手持牌概率模型」的输入
     * （当前确定化已天然排除全部已出牌，此历史供下一阶段偏置确定化/推断使用）。
     *
     * @param playerIndex 玩家下标（0-3）
     * @return 该玩家已出牌的不可变视图；未知玩家返回空列表
     */
    public List<Card> getPlayedCardsByPlayer(int playerIndex) {
        List<Card> cards = playedByPlayer.get(playerIndex);
        return cards == null ? List.of() : Collections.unmodifiableList(cards);
    }

    /**
     * 返回指定玩家至今已打出的牌数。
     *
     * @param playerIndex 玩家下标（0-3）
     */
    public int getPlayedCountByPlayer(int playerIndex) {
        List<Card> cards = playedByPlayer.get(playerIndex);
        return cards == null ? 0 : cards.size();
    }

    public void markVoidSuit(int playerIndex, Suit suit) {
        playerVoidSuits.computeIfAbsent(playerIndex, k -> new HashSet<>()).add(suit);
    }

    public boolean isVoid(int playerIndex, Suit suit) {
        Set<Suit> voids = playerVoidSuits.get(playerIndex);
        return voids != null && voids.contains(suit);
    }

    public int getRemainingCount(Suit suit) {
        return (int) allCards.stream()
            .filter(c -> c.getSuit() == suit && !playedCards.contains(c))
            .count();
    }

    public int getRemainingCount(Rank rank) {
        return (int) allCards.stream()
            .filter(c -> c.getRank() == rank && !playedCards.contains(c))
            .count();
    }

    public Set<Card> getPlayedCards() {
        return Collections.unmodifiableSet(playedCards);
    }

    public int getRemainingCardCount() {
        return allCards.size() - playedCards.size();
    }

    public List<Card> getSuitRemainingCards(Suit suit) {
        return allCards.stream()
            .filter(c -> c.getSuit() == suit && !playedCards.contains(c))
            .collect(Collectors.toList());
    }

    public List<Card> getRankRemainingCards(Rank rank) {
        return allCards.stream()
            .filter(c -> c.getRank() == rank && !playedCards.contains(c))
            .collect(Collectors.toList());
    }

    public Map<Suit, List<Card>> getPlayedCardsBySuit() {
        Map<Suit, List<Card>> result = new EnumMap<>(Suit.class);
        for (Suit suit : Suit.values()) {
            result.put(suit, new ArrayList<>());
        }
        for (Card card : playedCards) {
            if (card.getSuit() != null) {
                result.get(card.getSuit()).add(card);
            }
        }
        return result;
    }

    public Map<Rank, List<Card>> getPlayedCardsByRank() {
        Map<Rank, List<Card>> result = new EnumMap<>(Rank.class);
        for (Rank rank : Rank.values()) {
            result.put(rank, new ArrayList<>());
        }
        for (Card card : playedCards) {
            result.get(card.getRank()).add(card);
        }
        return result;
    }
}

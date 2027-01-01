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
package com.tlcsdm.game.daliandagunzifx.ui;

import com.badlogic.gdx.graphics.Color;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * {@link DesignTokens} 的单元测试：验证设计 token 的基本规格（间距递增、字号与尺寸为正、
 * 调色板不透明、{@code rgb} 解析正确），作为"单一来源"token 的回归保护（UI-04）。
 *
 * @author unknowIfGuestInDream
 */
class DesignTokensTest {

    @Test
    void testSpacingScaleIsStrictlyIncreasing() {
        assertTrue(DesignTokens.SPACE_XS < DesignTokens.SPACE_S
                && DesignTokens.SPACE_S < DesignTokens.SPACE_M
                && DesignTokens.SPACE_M < DesignTokens.SPACE_L
                && DesignTokens.SPACE_L < DesignTokens.SPACE_XL,
            "间距 token 必须严格递增 XS<S<M<L<XL");
    }

    @Test
    void testFontSizesArePositiveAndOrdered() {
        assertTrue(DesignTokens.FONT_SMALL > 0, "字号必须为正");
        assertTrue(DesignTokens.FONT_SMALL < DesignTokens.FONT_MEDIUM
                && DesignTokens.FONT_MEDIUM < DesignTokens.FONT_LARGE
                && DesignTokens.FONT_LARGE < DesignTokens.FONT_TITLE,
            "正文到标题的字号应递增");
    }

    @Test
    void testCardDimensionsArePortrait() {
        assertTrue(DesignTokens.CARD_WIDTH > 0 && DesignTokens.CARD_HEIGHT > 0, "卡牌尺寸必须为正");
        assertTrue(DesignTokens.CARD_HEIGHT > DesignTokens.CARD_WIDTH, "扑克牌应为竖版（高>宽）");
    }

    @Test
    void testCardShadowIsSubtle() {
        assertTrue(DesignTokens.CARD_SHADOW_OFFSET > 0, "投影偏移应为正");
        assertTrue(DesignTokens.CARD_SHADOW_ALPHA > 0f && DesignTokens.CARD_SHADOW_ALPHA < 0.5f,
            "投影应柔和（透明度在 0 与 0.5 之间）");
    }

    @Test
    void testTrickWinnerBadgeTokens() {
        // issue #221：「当前最大」奖章徽章——直径为正、金环宽度不超过半径（内芯可见）、金色不透明
        assertTrue(DesignTokens.BADGE_SIZE > 0, "徽章直径必须为正");
        assertTrue(DesignTokens.BADGE_RING > 0 && DesignTokens.BADGE_RING < DesignTokens.BADGE_SIZE / 2f,
            "金环宽度应为正且小于半径，内芯才可见");
        assertEquals(1f, DesignTokens.BADGE_RING_COLOR.a, 1e-6, "徽章外圈应不透明");
        assertEquals(1f, DesignTokens.BADGE_FACE.a, 1e-6, "徽章内芯应不透明");
    }

    @Test
    void testRgbParsesOpaqueColor() {
        Color gold = DesignTokens.rgb(0xffd700);
        assertEquals(1f, gold.r, 1e-6, "红色分量 0xff → 1.0");
        assertEquals(0xd7 / 255f, gold.g, 1e-6, "绿色分量 0xd7");
        assertEquals(0f, gold.b, 1e-6, "蓝色分量 0x00 → 0.0");
        assertEquals(1f, gold.a, 1e-6, "rgb 构造的颜色必须不透明");
        assertEquals(DesignTokens.GOLD, gold, "rgb(0xffd700) 应与 GOLD 常量一致");
    }

    @Test
    void testPaletteColorsAreOpaque() {
        Color[] solid = {DesignTokens.SPADE, DesignTokens.HEART, DesignTokens.DIAMOND,
            DesignTokens.CLUB, DesignTokens.JOKER_SMALL, DesignTokens.GOLD, DesignTokens.GOLD_BTN,
            DesignTokens.CARD_BACK, DesignTokens.CARD_FACE, DesignTokens.CARD_BORDER};
        for (Color c : solid) {
            assertEquals(1f, c.a, 1e-6, "基础调色板中的实色应不透明");
        }
        assertTrue(DesignTokens.HEART.r > DesignTokens.HEART.g
                && DesignTokens.HEART.r > DesignTokens.HEART.b,
            "红桃色应偏红");
    }
}

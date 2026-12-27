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
package com.tlcsdm.game.daliandagunzifx.ui;

import com.badlogic.gdx.graphics.Color;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * {@link Theme} 的单元测试：验证深 / 浅两套调色板的核心不变量——
 * 两种主题下桌面文字（前景）与背景保持相反的明度方向（即都可读），切换主题确实改变取色。
 * 这是审计 UI-01「浅色主题文字不适配」的回归保护。
 *
 * @author unknowIfGuestInDream
 */
class ThemeTest {

    /** 简易感知明度（无需 gamma 线性化，仅用于"更亮/更暗"的相对比较）。 */
    private static float luminance(Color c) {
        return 0.2126f * c.r + 0.7152f * c.g + 0.0722f * c.b;
    }

    @Test
    void testDarkThemeUsesLightForegroundOnDarkBackground() {
        Theme.apply(true);
        assertTrue(Theme.isDark(), "apply(true) 后应为深色主题");
        assertEquals(DesignTokens.TABLE_DARK, Theme.BACKGROUND, "深色主题背景应为深色桌布");
        assertEquals(DesignTokens.GOLD, Theme.ACCENT, "深色主题强调色应为金色");
        assertEquals(DesignTokens.STATUS_YELLOW, Theme.STATUS, "深色主题状态色应为亮黄色");
        assertTrue(luminance(Theme.FOREGROUND) > luminance(Theme.BACKGROUND),
            "深色主题下桌面前景文字应比背景更亮，保证可读");
    }

    @Test
    void testLightThemeUsesDarkForegroundOnLightBackground() {
        Theme.apply(false);
        assertFalse(Theme.isDark(), "apply(false) 后应为浅色主题");
        assertEquals(DesignTokens.TABLE_LIGHT, Theme.BACKGROUND, "浅色主题背景应为浅色桌布");
        assertTrue(luminance(Theme.FOREGROUND) < luminance(Theme.BACKGROUND),
            "浅色主题下桌面前景文字应比背景更暗，避免白字在浅绿桌布上不可读（UI-01）");
    }

    @Test
    void testAccentDarkensInLightTheme() {
        Theme.apply(true);
        float darkAccent = luminance(Theme.ACCENT);
        Theme.apply(false);
        float lightAccent = luminance(Theme.ACCENT);
        assertTrue(lightAccent < darkAccent,
            "浅色主题的强调色应比深色主题更暗，以在浅色桌布上维持对比度");
    }

    @Test
    void testTogglingThemeChangesForeground() {
        Theme.apply(true);
        Color darkFg = new Color(Theme.FOREGROUND);
        Theme.apply(false);
        Color lightFg = new Color(Theme.FOREGROUND);
        assertNotEquals(darkFg, lightFg, "深 / 浅主题的前景文字色必须不同");
    }

    @Test
    void testTextColorsAreOpaqueAndPanelIsTranslucent() {
        for (boolean dark : new boolean[]{true, false}) {
            // 由于 apply 带"相同主题跳过"的保护，先切到相反主题再切回，确保本次真正写入。
            Theme.apply(!dark);
            Theme.apply(dark);
            assertEquals(1f, Theme.FOREGROUND.a, 1e-6, "前景文字色必须不透明");
            assertEquals(1f, Theme.ACCENT.a, 1e-6, "强调色必须不透明");
            assertEquals(1f, Theme.STATUS.a, 1e-6, "状态色必须不透明");
            assertTrue(Theme.PANEL.a > 0f && Theme.PANEL.a < 1f, "面板背景应为半透明");
        }
    }
}

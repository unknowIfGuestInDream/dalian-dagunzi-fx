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

import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.ScreenAdapter;
import com.badlogic.gdx.graphics.Color;
import com.badlogic.gdx.graphics.GL20;
import com.badlogic.gdx.scenes.scene2d.Stage;
import com.badlogic.gdx.utils.viewport.ScreenViewport;
import com.tlcsdm.game.daliandagunzifx.DaGunZiGame;

/**
 * 所有界面的基类：封装 {@link Stage}、视口、清屏与生命周期。
 *
 * @author unknowIfGuestInDream
 */
public abstract class BaseStageScreen extends ScreenAdapter {

    protected final DaGunZiGame game;
    protected final Assets assets;
    protected final Stage stage;

    /** 本屏 UI 构建时所用的主题（深=true）。用于在再次显示时检测主题是否已变更。 */
    private boolean builtThemeDark;

    protected BaseStageScreen(DaGunZiGame game) {
        this.game = game;
        this.assets = game.getAssets();
        this.stage = new Stage(new ScreenViewport());
        // 构建子类 UI 前先按当前配置套用主题，确保面板/文字取到正确的主题色。
        Theme.refresh();
        this.builtThemeDark = Theme.isDark();
    }

    /** 当前主题下的牌桌背景色。 */
    protected Color backgroundColor() {
        return Theme.BACKGROUND;
    }

    @Override
    public void show() {
        applyThemeChangeIfNeeded();
        Gdx.input.setInputProcessor(stage);
    }

    /**
     * 同步当前主题；若与本屏构建时的主题不同，则触发 {@link #rebuildForTheme()} 整屏重建。
     * 供 {@code show()} 与「主题切换」入口共用，确保 {@code builtThemeDark} 与实际渲染一致。
     */
    protected final void applyThemeChangeIfNeeded() {
        Theme.refresh();
        // 仅刷新共享调色板不足以更新已复制颜色的标签与已烘焙的面板 drawable，须整屏重建以避免
        // 主题混杂（背景新、文字旧）。
        if (Theme.isDark() != builtThemeDark) {
            builtThemeDark = Theme.isDark();
            rebuildForTheme();
        }
    }

    /**
     * 主题在本屏显示期间发生变化时的重建钩子：能安全重建的屏幕（菜单/规则）重写此方法整屏重搭，
     * 使已构建的文字色与面板 drawable 跟随新主题。对局进行中的 {@code GameScreen} 不可中途重建
     * （且游戏内无主题入口，不会触发），故保留默认空实现。
     */
    protected void rebuildForTheme() {
    }

    @Override
    public void render(float delta) {
        Color bg = backgroundColor();
        Gdx.gl.glClearColor(bg.r, bg.g, bg.b, 1f);
        Gdx.gl.glClear(GL20.GL_COLOR_BUFFER_BIT);
        stage.act(delta);
        stage.draw();
    }

    @Override
    public void resize(int width, int height) {
        stage.getViewport().update(width, height, true);
    }

    @Override
    public void hide() {
        Gdx.input.setInputProcessor(null);
    }

    @Override
    public void dispose() {
        stage.dispose();
    }
}

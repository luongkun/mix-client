package mix.client.mixui.management.music;

import mix.client.mixui.Mix;

/**
 * 音乐播放的时机闸门：进主菜单暂停，进世界才恢复。
 *
 * <p>为什么需要单独一个类：原来这套逻辑写在 {@code GuiMixMainMenu} 上，
 * 恢复点是 {@code onGuiClosed()}。但「关掉主菜单」并不等于「开始玩游戏」——
 * 点一下「单人游戏」进的是存档列表，点「多人游戏」进的是服务器列表，
 * 玩家还在挑，音乐就已经响起来了。真正该开始的时机是<b>世界加载</b>
 * （{@code EventLoadWorld}，出自 {@code GuiDownloadTerrain.initGui}），
 * 也就是单机存档 / 服务器连接都已经选定之后。</p>
 *
 * <p>所以这把「暂停」和「恢复」拆成两个独立入口：
 * {@link #pauseForMenu()} 由主菜单调，{@link #resumeOnWorldJoin()} 由世界加载调。
 * 主菜单关掉时<b>什么都不做</b>——欠着的那一路继续欠着，一直留到真的进世界为止。</p>
 *
 * <p>只管本地播放器。电脑上别的应用（Spotify、浏览器）放的音乐是用户自己的事，
 * 进游戏菜单不该替用户把外面的歌暂停。</p>
 */
public final class MusicGate {

    /** 欠着的恢复位。不带 volatile：主菜单 initGui 与世界加载事件都在客户端线程。 */
    private static boolean pending;

    private MusicGate() {
    }

    /**
     * 主菜单露出时把正在播的音乐按下暂停，记一笔欠账。
     *
     * <p>只认「正在播」：用户自己手动暂停的那一路本来就不是 PLAYING，
     * 既不会被再按一次，也不会占到对应的位，将来自然也不会被复活。</p>
     */
    public static void pauseForMenu() {
        try {
            MusicManager musicManager = Mix.getInstance().getMusicManager();
            if(musicManager != null && musicManager.isPlaying()) {
                musicManager.pause();
                pending = true;
            }
        } catch (Throwable t) {
            // 音乐模块还没初始化时不该影响菜单打开
        }
    }

    /**
     * 世界加载完成时把欠下的那一路恢复回来。
     *
     * <p>恢复一次就把欠账清零，同一次进世界不会被
     * {@code EventLoadWorld} 与 {@code EventJoinServer} 各触发一次而重复 play。</p>
     *
     * <p>恢复前重新判状态：就算占了位，只要用户在这其间把播放状态改掉了
     * （比如手动继续播放），这就不会再动它。</p>
     */
    public static void resumeOnWorldJoin() {
        if(!pending) {
            return;
        }
        pending = false;
        try {
            Mix.getInstance().getMusicManager().resume();
        } catch (Throwable t) {
            // 同上
        }
    }
}

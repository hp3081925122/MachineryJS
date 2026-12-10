package com.hp.machineryjs.kubejs;

import com.hp.machineryjs.kubejs.event.MultiblockRegisterEventJS;
import dev.latvian.mods.kubejs.event.EventGroup;
import dev.latvian.mods.kubejs.event.EventHandler;

/**
 * MachineryJS 统一事件组：支持 /reload 热重载多方块结构、弹性仓室、UI 与脚本生命周期钩子。
 */
public interface MachineryEvents {
    EventGroup GROUP = EventGroup.of("MachineryEvents");

    EventHandler MULTIBLOCK = GROUP.server("multiblock", () -> MultiblockRegisterEventJS.class);
}

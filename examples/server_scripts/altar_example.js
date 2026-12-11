// 祭坛多方块示例（服务端）：放置到 kubejs/server_scripts/altar_example.js（支持 /reload）

MachineryEvents.multiblock(event => {
  event.create('kubejs:arcane_altar')
    .controller('kubejs:arcane_altar')
    // 5×5×2 经典开放式祭坛：底层石砖祭坛地面，上层中心放祭坛核心，四角放 4 座献祭基座 + 后方 1 座圣物台
    .pattern([
      [ // 第 0 层（基座地板）
        'BBBBB',
        'BGGGB',
        'BGAGB',
        'BGGGB',
        'BBBBB'
      ],
      [ // 第 1 层（祭坛本体与基座，空格默认任意方块）
        'P O P',
        '     ',
        '  @  ',
        '     ',
        'P   P'
      ]
    ])
    .where('B', 'minecraft:stone_bricks')
    .where('G', 'minecraft:chiseled_stone_bricks')
    .where('A', 'minecraft:obsidian')
    .where('O', p => p.allowPort('item_output'))
    .where('P', p => p.allowPort('item_input'))
    .portLimit('item_input', 4, 4)
    .portLimit('item_output', 1, 1)
    .workingSound('minecraft:block.beacon.ambient', 0.6, 1.2, 30)
    .workingTickInterval(5)
    .onWorkingTick(ctx => {
      ctx.spawnParticle('minecraft:enchant', 0, 1, 0, 6)
    })
    .onFinish(ctx => {
      ctx.spawnParticle('minecraft:totem_of_undying', 0, 1, 0, 16)
      ctx.playSound('minecraft:ui.toast.challenge_complete', 0.7, 1.1)
    })
})

ServerEvents.recipes(event => {
  // 玩法：右键中央祭坛放上铁剑（作为催化剂/中心器皿），右键周围 4 座基座放上 4 样材料，
  // 仪式自动启动并在圣物台悬浮产出附魔/高阶产物（或用 onFinish 的 ctx.setControllerSlot 直接替换中心物品）
  event.recipes.machineryjs.process('kubejs:arcane_altar')
    .duration(100)
    .itemIn('minecraft:diamond')
    .itemIn('minecraft:gold_ingot')
    .itemIn('minecraft:blaze_powder')
    .itemIn('minecraft:ender_pearl')
    .requireControllerSlot(0, 'minecraft:iron_sword')
    .itemOut('minecraft:diamond_sword')
    .jeiInfo('将铁剑右键置于中央祭坛，四周基座放入祭品即可启动仪式')
})

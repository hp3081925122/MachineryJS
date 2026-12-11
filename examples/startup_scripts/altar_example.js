// 祭坛多方块示例（启动期）：放置到 kubejs/startup_scripts/altar_example.js
// 演示：中央祭坛控制器 + 4 座右键放物献祭基座 + 1 座成品展示基座（原生 3D 悬浮旋转，无需 GeckoLib）

StartupEvents.registry('block', event => {
  // 中央祭坛控制器：.altar() 一键开启 1 格中心槽位、右键直接存取、上方悬浮展示物品
  event.create('kubejs:arcane_altar', 'machineryjs:controller')
    .displayName('奥术祭坛核心')
    .altar(1.2)
    .hardness(4.0)

  // 献祭输入基座：.pedestal() 一键开启 1 槽位、单格上限 1、右键直接放物/空手取物、上方悬浮展示
  event.create('kubejs:arcane_pedestal', 'machineryjs:item_input_port')
    .displayName('奥术献祭基座')
    .pedestal(1.15)
    .hardness(3.0)

  // 可选：成品输出基座（仪式完成后产物悬浮在基座上，右键直接拿走）
  event.create('kubejs:arcane_output_pedestal', 'machineryjs:item_output_port')
    .displayName('奥术圣物台')
    .pedestal(1.15)
    .hardness(3.0)
})

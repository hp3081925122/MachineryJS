// 示例启动期脚本：放置到 kubejs/startup_scripts/machineryjs_example.js
// 由 KubeJS 自行按需注册控制器、通用可复用仓室与结构外壳方块

StartupEvents.registry('block', event => {
  event.create('kubejs:steel_casing')
    .displayName('钢制机械外壳')
    .hardness(3.5)

  event.create('kubejs:electric_blast_furnace', 'machineryjs:controller')
    .displayName('电力高炉控制器')
    .workingBlockState()
    .controllerSlots(1)

  event.create('kubejs:steel_item_in', 'machineryjs:item_input_port')
    .displayName('钢制物品输入总线')
    .slots(9)
    .autoPull(true)
    .portTier('steel')

  event.create('kubejs:steel_item_out', 'machineryjs:item_output_port')
    .displayName('钢制物品输出总线')
    .slots(9)
    .autoPush(true)
    .portTier('steel')

  event.create('kubejs:steel_fluid_in', 'machineryjs:fluid_input_port')
    .displayName('钢制流体输入仓')
    .capacity(16000)
    .tanks(1)
    .portTier('steel')

  event.create('kubejs:steel_energy_in', 'machineryjs:energy_input_port')
    .displayName('钢制能量输入仓')
    .capacity(200000)
    .maxReceive(4096)
    .portTier('steel')
})

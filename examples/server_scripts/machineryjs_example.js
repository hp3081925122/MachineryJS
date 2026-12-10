// 示例服务端脚本：放置到 kubejs/server_scripts/machineryjs_example.js（全部支持 /reload 热重载）

MachineryEvents.multiblock(event => {
  event.create('kubejs:electric_blast_furnace')
    .controller('kubejs:electric_blast_furnace')
    .pattern([
      [
        'CCC',
        'CCC',
        'C@C'
      ],
      [
        'KKK',
        'K K',
        'KKK'
      ],
      [
        'CCC',
        'CCC',
        'CCC'
      ]
    ])
    .where('C', p => p
      .block('kubejs:steel_casing')
      .allowPorts(['item_input', 'item_output', 'fluid_input', 'energy_input'])
    )
    .where('K', p => p.block('minecraft:copper_block').block('minecraft:gold_block'))
    .where(' ', p => p.air())
    .portLimit('item_input', 1, 4)
    .portLimit('item_output', 1, 4)
    .portLimit('energy_input', 1, 2)
    .ui(ui => ui
      .size(176, 184)
      .energyBar(10, 20, 14, 58)
      .fluidBar(28, 20, 16, 58, 0)
      .progressBar(52, 22, 92, 14, null, 'right')
      .errorPanel(52, 40, 92, 38)
      .statusIndicator(154, 20)
      .redstoneButton(150, 38)
      .previewButton(150, 60)
      .controllerSlot(0, 80, 82)
      .dynamicText(10, 84, ctx => `温度: ${ctx.machineData.coilTemp || 1800}K`)
      .playerInventory(8, 102)
    )
    .onForm(ctx => {
      let goldCoils = ctx.countMatched('K', 'minecraft:gold_block')
      ctx.machineData.coilTemp = goldCoils >= 8 ? 3600 : 1800
    })
    .modifyDuration((ctx, baseTicks) => {
      return (ctx.machineData.coilTemp || 1800) >= 3600 ? Math.max(1, Math.floor(baseTicks * 0.5)) : baseTicks
    })
    .modifyParallel((ctx, baseParallel) => {
      let chip = ctx.getControllerSlot(0)
      return (!chip.empty && chip.id === 'minecraft:diamond') ? 4 : baseParallel
    })
    .workingTickInterval(10)
    .onWorkingTick(ctx => {
      ctx.spawnParticle('minecraft:flame', 0, 1, -1, 3)
    })
})

ServerEvents.recipes(event => {
  event.recipes.machineryjs.process('kubejs:electric_blast_furnace')
    .duration(100)
    .energyPerTick(64)
    .itemIn('2x minecraft:raw_iron')
    .itemIn('minecraft:coal')
    .fluidIn('minecraft:water', 250)
    .itemOut('3x minecraft:iron_ingot')
    .itemOut('minecraft:gold_nugget @ 35%')
})

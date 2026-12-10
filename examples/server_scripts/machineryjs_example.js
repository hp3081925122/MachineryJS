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
    .repeatableLayer(1, 1, 4)
    .onEnergyLoss('decay')
    .workingSound('minecraft:block.blastfurnace.fire_crackle', 0.6, 1.0, 20)
    .portLimit('item_input', 1, 4)
    .portLimit('item_output', 1, 4)
    .portLimit('energy_input', 1, 2)
    .ui(ui => ui
      .size(176, 194)
      .energyBar(10, 20, 14, 68)
      .fluidBar(28, 20, 16, 68, 0)
      .progressBar(52, 20, 92, 14, null, 'right')
      .errorPanel(52, 38, 92, 50)
      .statusIndicator(154, 18)
      .redstoneButton(150, 34)
      .previewButton(150, 54)
      .buildButton(150, 74)
      .controllerSlot(0, 80, 92)
      .dynamicText(10, 96, ctx => `${ctx.machineData.coilTemp || 1800}K x${ctx.repeatCount}`)
      .playerInventory(8, 112)
    )
    .onForm(ctx => {
      let goldCoils = ctx.countMatched('K', 'minecraft:gold_block')
      ctx.machineData.coilTemp = goldCoils >= 8 * ctx.repeatCount ? 3600 : 1800
    })
    .beforeRecipe(ctx => {
      let minTemp = ctx.recipeData.minTemp || 0
      let curTemp = ctx.machineData.coilTemp || 1800
      if (curTemp < minTemp) {
        ctx.cancel(`温度不足: 需要 ${minTemp}K`)
      }
    })
    .modifyDuration((ctx, baseTicks) => {
      let tempFactor = (ctx.machineData.coilTemp || 1800) >= 3600 ? 0.5 : 1.0
      return Math.max(1, Math.floor(baseTicks * tempFactor / ctx.repeatCount))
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
    .data({ minTemp: 1800 })
    .jeiInfo('需要 1800K 以上线圈')

  event.recipes.machineryjs.process('kubejs:electric_blast_furnace')
    .duration(160)
    .energyPerTick(128)
    .itemIn('minecraft:diamond')
    .itemOut('minecraft:netherite_scrap')
    .requireControllerSlot(0, 'minecraft:blaze_rod')
    .data({ minTemp: 3600 })
    .jeiInfo('需要 3600K 金块线圈 + 控制器槽位放入烈焰棒')
})

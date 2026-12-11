// MachineryJS TypeScript 类型声明（供 ProbeJS / VS Code 智能补全使用）

declare type MachineryPortRole =
  | 'item_input'
  | 'item_output'
  | 'fluid_input'
  | 'fluid_output'
  | 'energy_input'
  | 'energy_output';

declare type MachineryFillDirection = 'right' | 'left' | 'up' | 'down';
declare type MachineryEnergyLossPolicy = 'pause' | 'decay' | 'reset';

declare interface MachineryMachineContext {
  readonly level: any;
  readonly pos: any;
  readonly facing: any;
  readonly machineId: string;
  readonly formed: boolean;
  readonly working: boolean;
  readonly suspended: boolean;
  readonly progress: number;
  readonly duration: number;
  readonly parallel: number;
  readonly repeatCount: number;
  readonly recipe: any | null;
  readonly recipeId: string | null;
  readonly recipeData: Record<string, any>;
  readonly machineData: Record<string, any>;
  readonly totalEnergy: number;
  readonly maxEnergy: number;
  getRecipeData(key: string): any;
  countMatched(symbol: string, blockOrTag: string): number;
  getControllerSlot(index: number): any;
  setControllerSlot(index: number, stack: any): void;
  spawnItem(stack: any, relX: number, relY: number, relZ: number): void;
  getPorts(role: MachineryPortRole): any[];
  spawnParticle(particleId: string, relX: number, relY: number, relZ: number, count: number): void;
  spawnParticle(particleId: string, relX: number, relY: number, relZ: number, count: number, dx: number, dy: number, dz: number, speed: number): void;
  playSound(soundId: string, volume: number, pitch: number): void;
  cancel(reason?: string): void;
  markDirty(): void;
}

declare interface MachineryKeyBuilder {
  block(blockSpec: string): this;
  tag(tagId: string): this;
  property(name: string, value: string): this;
  air(): this;
  any(): this;
  allowPort(role: MachineryPortRole): this;
  allowPorts(roles: MachineryPortRole | MachineryPortRole[]): this;
  allowPortTiers(tiers: string | string[]): this;
  predicate(fn: (state: any) => boolean, description?: string): this;
  description(desc: string): this;
}

declare interface MachineryUiBuilder {
  size(width: number, height: number): this;
  background(texturePath: string, texWidth?: number, texHeight?: number): this;
  progressBar(x: number, y: number, width: number, height: number, texture?: string | null, direction?: MachineryFillDirection): this;
  energyBar(x: number, y: number, width: number, height: number, texture?: string | null, outputMode?: boolean): this;
  outputEnergyBar(x: number, y: number, width: number, height: number): this;
  fluidBar(x: number, y: number, width: number, height: number, tankIndex: number, outputMode?: boolean): this;
  outputFluidBar(x: number, y: number, width: number, height: number, tankIndex: number): this;
  statusIndicator(x: number, y: number): this;
  errorPanel(x: number, y: number, width: number, height: number): this;
  label(x: number, y: number, text: string, color?: number): this;
  dynamicText(x: number, y: number, provider: (ctx: MachineryMachineContext) => any): this;
  dynamicText(x: number, y: number, color: number, provider: (ctx: MachineryMachineContext) => any): this;
  image(x: number, y: number, width: number, height: number, texture: string, u?: number, v?: number, texW?: number, texH?: number): this;
  redstoneButton(x: number, y: number): this;
  previewButton(x: number, y: number): this;
  buildButton(x: number, y: number): this;
  button(x: number, y: number, width: number, height: number, id: string, label: string, onClick: (ctx: MachineryMachineContext) => void): this;
  controllerSlot(slotIndex: number, x: number, y: number): this;
  playerInventory(x: number, y: number): this;
}

declare interface MachineryGeoModelBuilder {
  geo(geoPath: string): this;
  texture(texturePath: string): this;
  animation(animationPath?: string | null): this;
  idleAnimation(name: string): this;
  workingAnimation(name: string): this;
  offset(x: number, y: number, z: number): this;
  scale(scale: number): this;
  hideController(hide: boolean): this;
  autoGlowing(enabled: boolean): this;
  hideSymbols(symbols: string | string[]): this;
}

declare interface MachineryMachineBuilder {
  controller(controllerBlockId: string): this;
  controllerSymbol(symbol: string): this;
  displayName(name: any): this;
  pattern(layers: string[][]): this;
  aisle(...rows: string[]): this;
  where(symbol: string, matcher: string | ((builder: MachineryKeyBuilder) => void)): this;
  portLimit(role: MachineryPortRole, minCount: number, maxCount: number): this;
  portTier(role: MachineryPortRole, tiers: string | string[]): this;
  allowSharedPorts(allow: boolean): this;
  workingTickInterval(ticks: number): this;
  fallbackCheckInterval(ticks: number): this;
  baseParallel(parallel: number): this;
  repeatableLayer(layerIndex: number, minRepeat: number, maxRepeat: number): this;
  onEnergyLoss(policy: MachineryEnergyLossPolicy): this;
  workingSound(soundId: string, volume?: number, pitch?: number, intervalTicks?: number): this;
  formedGeoModel(geoPath: string, texturePath: string, animationPath?: string | null): this;
  formedGeoModel(configurer: (model: MachineryGeoModelBuilder) => void): this;
  ui(configurer: (ui: MachineryUiBuilder) => void): this;
  onForm(hook: (ctx: MachineryMachineContext) => void): this;
  onBreak(hook: (ctx: MachineryMachineContext) => void): this;
  beforeRecipe(hook: (ctx: MachineryMachineContext) => void): this;
  modifyDuration(fn: (ctx: MachineryMachineContext, baseTicks: number) => number): this;
  modifyParallel(fn: (ctx: MachineryMachineContext, baseParallel: number) => number): this;
  modifyEnergy(fn: (ctx: MachineryMachineContext, baseFePerTick: number) => number): this;
  onWorkingTick(hook: (ctx: MachineryMachineContext) => void): this;
  onFinish(hook: (ctx: MachineryMachineContext) => void): this;
}

declare interface MachineryMultiblockEvent {
  create(machineId: string): MachineryMachineBuilder;
}

declare const MachineryEvents: {
  multiblock(handler: (event: MachineryMultiblockEvent) => void): void;
};

declare interface MachineryProcessRecipe {
  duration(ticks: number): this;
  energyPerTick(fePerTick: number): this;
  generateEnergyPerTick(fePerTick: number): this;
  energyTotal(totalFe: number): this;
  priority(priority: number): this;
  itemIn(input: any, chance?: number): this;
  catalystItem(input: any): this;
  fluidIn(fluidOrTag: any, amount: number, chance?: number): this;
  catalystFluid(fluidOrTag: any, amount: number): this;
  itemOut(output: any, chance?: number): this;
  fluidOut(fluidOrStack: any, amount: number, chance?: number): this;
  requireControllerSlot(slotIndex: number, itemOrTag: any): this;
  data(entries: Record<string, any>): this;
  data(key: string, value: any): this;
  jeiInfo(line: string): this;
  info(line: string): this;
  id(id: string): this;
}

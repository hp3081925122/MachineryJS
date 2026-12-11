# MachineryJS

面向 **Minecraft 1.20.1 (Forge)** 与 **KubeJS 6** 的现代多方块机器与祭坛框架（MIT 协议）。

- **CurseForge**：https://www.curseforge.com/minecraft/mc-mods/machineryjs （Project ID：`1866705`）
- **GitHub**：https://github.com/hp3081925122/MachineryJS
- **Wiki 文档**：https://github.com/hp3081925122/MachineryJS/wiki

## 核心特性

- **完全由 KubeJS 自注册控制器与仓室**：内置 `machineryjs:controller` 与 6 类可跨机器复用的仓室构建器（物品输入/输出总线、流体输入/输出仓、FE 能量输入/输出仓）；物品仓与控制器均支持 `.worldInteraction()` / `.displayItem()` 以及 `.pedestal()` / `.altar()` 一键预设，无需弹出 UI 即可右键直接放入/取出并 3D 悬浮展示物品（适合祭坛/仪式类多方块）。
- **热重载蓝图、可变层数与弹性仓室**：`MachineryEvents.multiblock` 支持按层切片字符串模板、4 向水平自动旋转、标签/属性/仓室角色约束、`.repeatableLayer(layerIndex, min, max)` 纵向可变叠层、`.onEnergyLoss('pause' | 'decay' | 'reset')` 缺电策略、`.workingSound(...)` 工作音效简写与 `/reload` 热重载。
- **性能与跨区块安全**：按维度与区块分桶的事件驱动空间索引（不每 tick 扫 3D 矩阵）；跨未加载区块时自动切入 `SUSPENDED` 冻结保留进度，绝不误拆、绝不强加载区块。
- **多方块加工配方与生命周期钩子**：`event.recipes.machineryjs.process(machineId)` 支持多物品/流体输入输出、催化剂、概率输出（含 `'item @ 35%'` 简写）、持续/一次性耗能与发电、`.data({...})` 配方自定义元数据（钩子通过 `ctx.recipeData` 读取）、`.jeiInfo(...)` JEI/EMI 条件说明、`.requireControllerSlot(slotIndex, 'item_or_tag')` 控制器槽位过滤与催化剂展示，以及完整生命周期钩子。
- **默认回退 UI + KJS 声明式自定义面板**：不写 UI 时自带默认状态/报错/进度/能量/辅助搭建面板；支持自定义背景、进度条、能量条、流体槽、动态文本、自定义按钮、辅助搭建按钮与控制器自带槽位。
- **生存模式背包辅助搭建、全息投影与 JEI / EMI 集成**：空手潜行右键切换光影兼容的世界内全息投影（潜行滚轮逐层切片、错块标红）；手持方块潜行右键未成型控制器或点击界面 `B` 按钮自动从背包消耗材料辅助搭建；安装 JEI 或 EMI 时自动提供 3D 可旋转多方块结构页与配方页。
- **可选 GeckoLib 成型整体模型与代理占位方块**：安装 GeckoLib 时支持通过 `.formedGeoModel(...)` 在成型后把普通原版/外模组结构方块安全替换为不可见代理占位方块（完整代理碰撞箱、挖掘速度、工具等级、精准掉落、中键取块并防活塞推动，拆解/破块/爆炸无损还原），由控制器统一渲染 `.geo.json` + `.animation.json` 整体大模型与待机/运行动画，右键任意代理块统一打开控制器界面；未安装 GeckoLib 时自动零报错降级保留原方块可见。

## 示例脚本

见 `examples/startup_scripts/machineryjs_example.js` 与 `examples/server_scripts/machineryjs_example.js`。

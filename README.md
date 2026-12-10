# MachineryJS

面向 **Minecraft 1.21.1 (NeoForge)** 与 **KubeJS 7** 的现代多方块机器框架（MIT 协议）。

## 核心特性

- **完全由 KubeJS 自注册控制器与仓室**：内置 `machineryjs:controller` 与 6 类可跨机器复用的仓室构建器（物品输入/输出总线、流体输入/输出仓、FE 能量输入/输出仓）。
- **热重载蓝图与弹性仓室**：`MachineryEvents.multiblock` 支持按层切片字符串模板、4 向水平自动旋转、标签/属性/仓室角色约束与 `/reload` 热重载。
- **性能与跨区块安全**：按维度与区块分桶的事件驱动空间索引（不每 tick 扫 3D 矩阵）；跨未加载区块时自动切入 `SUSPENDED` 冻结保留进度，绝不误拆、绝不强加载区块。
- **多方块加工配方与生命周期钩子**：`event.recipes.machineryjs.process(machineId)` 支持多物品/流体输入输出、催化剂、概率输出（含 `'item @ 35%'` 简写）、持续/一次性耗能与发电，以及 `onForm` / `onBreak` / `beforeRecipe` / `modifyDuration` / `modifyParallel` / `modifyEnergy` / `onWorkingTick` / `onFinish` 钩子。
- **默认回退 UI + KJS 声明式自定义面板**：不写 UI 时自带默认状态/报错/进度/能量面板；支持自定义背景、进度条、能量条、流体槽、动态文本、自定义按钮与控制器自带槽位。
- **玩家搭建指引与 JEI / EMI 集成**：潜行右键控制器或点界面按钮开启光影兼容的世界内全息投影（潜行滚轮逐层切片、错块标红）；安装 JEI 或 EMI 时自动提供 3D 可旋转多方块结构页与配方页。

## 示例脚本

见 `examples/startup_scripts/machineryjs_example.js` 与 `examples/server_scripts/machineryjs_example.js`。

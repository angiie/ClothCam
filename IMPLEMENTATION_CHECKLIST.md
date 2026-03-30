# ClothCam 实现清单

## P0-项目骨架

- [x] 建 Android 工程（Kotlin + Compose + minSdk 26）
- [x] 建模块：`core/device-profile`、`feature/camera`、`feature/display`、`feature/remote-control`
- [x] 接基础依赖（CameraX、Ktor、Lifecycle、Serialization）
- [x] 定统一状态模型：CameraState / RemoteEvent / ErrorCode

## P1-机型适配层（先做）

- [x] 实现 `DeviceProfile` 数据结构
- [x] 实现 `DeviceProfileProvider`（按 `MANUFACTURER+MODEL` 匹配）
- [x] 录入手头机型参数（变焦范围、长焦区间、分辨率、Torch能力）
- [x] 加 `defaultProfile` 降级策略（未知机型可跑）

## P2-相机主链路

- [x] CameraX 预览（PreviewView）
- [x] 拍照（ImageCapture）
- [x] 灯光开关（Torch）
- [x] 变焦（ZoomRatio）
- [x] 镜头模式切换策略（wide/tele，先策略切换后再机型微调）
- [x] 相机状态回传（torch/zoom/shooting/error）

## P3-外接显示器监看

- [x] 监听外接屏连接状态（DisplayManager）
- [x] 实现 `Presentation` 副屏页面
- [x] 副屏显示预览与拍摄状态
- [x] 插拔显示器生命周期恢复（不中断主流程）

## P4-局域网控制（Remote）

- [x] 内嵌 Ktor Server 启动/停止
- [x] HTTP 接口：`/health`、`/api/status`、`/api/capture`、`/api/torch`、`/api/zoom`、`/api/lens`
- [x] WebSocket：`/ws`（命令接收 + 状态广播）
- [x] 指令路由到 `CameraFacade`
- [x] 返回标准错误码（参数错/执行错/相机忙）

## P5-控制端页面（内置简版）

- [x] 内置极简 Web 控制页（Capture/Torch/Zoom/Lens）
- [x] 显示实时状态与错误
- [x] 显示最近一张拍照结果（先 URI 文本，后续再缩略图）

## P6-数据落盘与任务信息

- [x] MediaStore 保存图片
- [x] 返回可访问 URI
- [x] 记录基础元数据（时间、机型、焦段、曝光补偿）
- [x] 预留款号/批次字段（先不做复杂流程）

## P7-稳定性与恢复

- [x] 前后台切换恢复相机会话
- [x] 异常兜底：相机不可用、权限拒绝、网络断开
- [x] 长时间运行保护：状态采样日志 + 热状态告警事件
- [x] WebSocket 断线重连与会话清理

## P8-验收清单（自用场景）

- [ ] 同机型连续拍摄 200 张无崩溃
- [ ] 局域网控制延迟可接受（按钮到动作稳定）
- [ ] 外接屏插拔 20 次流程不中断
- [ ] 长焦/灯光在目标机型上行为一致
- [ ] 一键恢复（异常后 5 秒内回到可拍状态）

## P9-可选增强（第二阶段）

- [ ] NSD 服务发现（免手输 IP）
- [ ] 简单鉴权（一次性 PIN）
- [ ] 缩略图回传
- [ ] Camera2 Interop 定点增强（仅针对个别机型）

# LiveLab

从 CameraX、MediaCodec、FLV、RTMP 到 SRS 的 Android 直播实战工程。

## 当前里程碑

- 主播端运行时权限与前置摄像头预览
- `live-core` 已定义发布器配置和生命周期边界
- 下一步：CameraX `ImageAnalysis` / `AudioRecord` 接入 MediaCodec，生成 H.264/AAC 编码帧

## 计划链路

`CameraX + AudioRecord → MediaCodec → FLV Muxer → RTMP Client → SRS → HTTP-FLV/HLS → Media3`

## 运行

使用 Android Studio 打开根目录，同步 Gradle 后运行 `app` 模块。设备最低 Android 8.0（API 26）。

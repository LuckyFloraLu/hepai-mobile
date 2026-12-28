# 合拍移动端交互原型

[打开 Figma 原型](https://www.figma.com/proto/YNSFoq4ZifVYUldrlj4jdo/Hepai?page-id=0%3A1&node-id=1-2&starting-point-node-id=1%3A2&scaling=scale-down) · [编辑画板](https://www.figma.com/design/YNSFoq4ZifVYUldrlj4jdo?node-id=1-2)

直接用浏览器打开 index.html。运行 `node prototype/offline.mjs` 可在仓库的 artifacts/Hepai.html 生成带示例素材的独立文件，无需安装依赖。

1. 点「开始合拍」，选示范视频和我的视频。也可以点「体验示例」直接确认片段。
2. 拖动时间轴两端裁剪，或通过音频辅助调整重叠区间。拖动小窗移动位置，拉左下角或双指缩放，单击交换画面，双击恢复默认大小和位置。
3. 点工具栏右侧的「智能对齐」。桌面宽屏右侧可以模拟识别异常，左侧可切换流程阶段。
4. 长按主画面查看原片，松开恢复。切换并排对比，试听配乐。
5. 点右下角「保存」，模拟导出后点「再练一次」，检查示范选区与设置是否保留。

Figma 用静帧和预设状态展示跳转。小窗手势请在浏览器版体验。浏览器使用原有 mobile-interaction 原型中的 20 秒样片、预先对齐的视频和独立音轨，封面来自相应样片。首页主视觉由 AI 生成。相册展示的是同一组素材的不同封面。更改参数不会重新运算视频，导出和分享不会产生文件或对外发送。浏览器可用本地存储时会记录练习。

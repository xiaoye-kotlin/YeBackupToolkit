package com.xiaoye.yeui

/**
 * YeUI 自研液态玻璃着色器源码（AGSL）。
 *
 * 由两部分光学模型合成：
 * 1. 圆角矩形 SDF 边缘折射：在距离圆角边缘 [refractionHeight] 的近边缘带内，
 *    沿 SDF 法线方向按圆弧映射外推采样坐标，形成「边缘把身后内容掰弯」的透镜感；
 *    [depthEffect] 叠加径向景深偏移，使厚玻璃的立体弯折更明显。
 * 2. 中心放大镜：以玻璃中心为原点把采样坐标按 [magnify] 反比收缩，
 *    于是身后内容在玻璃里看起来被放大，与边缘折射共同构成液态玻璃特征。
 *
 * 该源码可直接在支持运行时着色器的平台上编译使用，也可供自定义渲染管线复用。
 */
object YeGlassShaders {

    /** 圆角矩形符号距离场与法线工具函数。 */
    const val SDF: String = """
float radiusAt(float2 coord, float4 radii) {
    if (coord.x >= 0.0) {
        if (coord.y <= 0.0) return radii.y;
        else return radii.z;
    } else {
        if (coord.y <= 0.0) return radii.x;
        else return radii.w;
    }
}
float sdRoundedRect(float2 coord, float2 halfSize, float radius) {
    float2 cornerCoord = abs(coord) - (halfSize - float2(radius));
    float outside = length(max(cornerCoord, 0.0)) - radius;
    float inside = min(max(cornerCoord.x, cornerCoord.y), 0.0);
    return outside + inside;
}
float2 gradSdRoundedRect(float2 coord, float2 halfSize, float radius) {
    float2 cornerCoord = abs(coord) - (halfSize - float2(radius));
    if (cornerCoord.x >= 0.0 || cornerCoord.y >= 0.0) {
        return sign(coord) * normalize(max(cornerCoord, 0.0));
    } else {
        float gradX = step(cornerCoord.y, cornerCoord.x);
        return sign(coord) * float2(gradX, 1.0 - gradX);
    }
}
float circleMap(float x) {
    return 1.0 - sqrt(1.0 - x * x);
}
"""

    /** 圆角折射透镜（单独使用）。 */
    const val REFRACTION_LENS: String = """
uniform shader content;
uniform float2 size;
uniform float4 cornerRadii;
uniform float refractionHeight;
uniform float refractionAmount;
uniform float depthEffect;
$SDF
half4 main(float2 coord) {
    float2 halfSize = size * 0.5;
    float2 centered = coord - halfSize;
    float radius = radiusAt(centered, cornerRadii);
    float sd = sdRoundedRect(centered, halfSize, radius);
    if (-sd >= refractionHeight) return content.eval(coord);
    sd = min(sd, 0.0);
    float d = circleMap(1.0 - -sd / refractionHeight) * refractionAmount;
    float gradRadius = min(radius * 1.5, min(halfSize.x, halfSize.y));
    float2 grad = normalize(gradSdRoundedRect(centered, halfSize, gradRadius) + depthEffect * normalize(centered));
    return content.eval(coord + d * grad);
}
"""

    /** 中心放大镜（单独使用）。 */
    const val MAGNIFY: String = """
uniform shader content;
uniform float2 center;
uniform float scale;
half4 main(float2 coord) {
    float2 d = coord - center;
    return content.eval(center + d / scale);
}
"""

    /** 折射 + 放大镜一体着色器（推荐）。 */
    const val LIQUID_LENS: String = """
uniform shader content;
uniform float2 size;
uniform float4 cornerRadii;
uniform float refractionHeight;
uniform float refractionAmount;
uniform float depthEffect;
uniform float magnify;
$SDF
half4 main(float2 coord) {
    float2 halfSize = size * 0.5;
    float2 centered = coord - halfSize;
    float radius = radiusAt(centered, cornerRadii);
    float sd = sdRoundedRect(centered, halfSize, radius);
    float2 p = coord;
    if (-sd < refractionHeight) {
        float clampedSd = min(sd, 0.0);
        float d = circleMap(1.0 - -clampedSd / refractionHeight) * refractionAmount;
        float gradRadius = min(radius * 1.5, min(halfSize.x, halfSize.y));
        float2 grad = normalize(gradSdRoundedRect(centered, halfSize, gradRadius) + depthEffect * normalize(centered));
        p = coord + d * grad;
    }
    if (magnify > 1.001) {
        float2 dv = p - halfSize;
        p = halfSize + dv / magnify;
    }
    return content.eval(p);
}
"""
}

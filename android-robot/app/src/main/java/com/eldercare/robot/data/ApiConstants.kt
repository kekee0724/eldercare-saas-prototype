package com.eldercare.robot.data

/** 统一公网入口；所有接口均使用相对 /api 路径，不暴露本机地址与端口。 */
object ApiConstants {
    const val BASE_URL = "https://eldercare.0520888.xyz/"
    const val DEMO_SMS_CODE = "246810"
    const val TENANT_DISABLED_MESSAGE = "这个服务站暂时停止服务了，请联系社区工作人员"
}

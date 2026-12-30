package com.eldercare.service;

import java.util.Map;

/**
 * 微信开放平台 OAuth 接口骨架。
 * 真实接通需要微信开放平台企业资质、创建移动应用并取得 AppID/AppSecret 审核通过后，
 * 由配置注入实现；当前演示环境仅提供「演示绑定流程」预览，不冒充已接通。
 */
public interface WechatOAuthService {
    boolean isConnected();

    String providerName();

    Map<String, Object> status();

    String authorizeUrl(String tenantId);

    Map<String, Object> exchangeCodeForIdentity(String code);

    void bindAccount(String tenantId, String username, String openid, String unionid);
}

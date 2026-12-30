package com.eldercare.service;

import com.eldercare.common.BusinessException;
import org.springframework.stereotype.Service;

import java.util.LinkedHashMap;
import java.util.Map;

/** 未接通实现：明确返回未接通状态，真实绑定接口返回 501，不伪造微信身份。 */
@Service
public class DemoOnlyWechatOAuthService implements WechatOAuthService {
    public static final String NOT_CONNECTED_MESSAGE =
            "微信登录尚未接通，需要微信开放平台资质与 AppID 审核；当前仅为演示绑定流程预览";

    @Override
    public boolean isConnected() {
        return false;
    }

    @Override
    public String providerName() {
        return "NOT_CONNECTED_DEMO_PREVIEW";
    }

    @Override
    public Map<String, Object> status() {
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("connected", false);
        result.put("mode", "DEMO_BINDING_PREVIEW");
        result.put("provider", providerName());
        result.put("message", NOT_CONNECTED_MESSAGE);
        result.put("requirements", "微信开放平台企业资质、移动应用创建、AppID/AppSecret 审核、回调域名与 UnionID 机制");
        result.put("reservedAccountFields", new String[]{"wechat_openid", "wechat_unionid"});
        result.put("reservedEndpoints", new String[]{"GET /api/auth/wechat/status", "POST /api/auth/wechat/demo-bind", "POST /api/auth/wechat/bind"});
        return result;
    }

    @Override
    public String authorizeUrl(String tenantId) {
        throw new BusinessException(501, NOT_CONNECTED_MESSAGE);
    }

    @Override
    public Map<String, Object> exchangeCodeForIdentity(String code) {
        throw new BusinessException(501, NOT_CONNECTED_MESSAGE);
    }

    @Override
    public void bindAccount(String tenantId, String username, String openid, String unionid) {
        throw new BusinessException(501, NOT_CONNECTED_MESSAGE);
    }
}

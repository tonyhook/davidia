package cc.tonyhook.davidia.core.client;

import cc.tonyhook.davidia.core.crypto.SecretCipher;
import cc.tonyhook.davidia.core.error.ResourceNotFoundException;
import cc.tonyhook.davidia.core.plugin.ClientDeployment;
import cc.tonyhook.davidia.core.plugin.ClientPlatform;
import cc.tonyhook.davidia.core.plugin.ManagedWechatService;
import cc.tonyhook.davidia.wechat.WechatClient;
import cc.tonyhook.davidia.wechat.WechatCredential;
import cc.tonyhook.davidia.wechat.WechatService;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;

@Service
class DeploymentWechat implements ManagedWechatService {
    private final DeploymentAccess access;
    private final JdbcClient jdbc;
    private final SecretCipher cipher;
    private final WechatService wechat;

    DeploymentWechat(
            DeploymentAccess access,
            JdbcClient jdbc,
            SecretCipher cipher,
            WechatService wechat) {
        this.access = access;
        this.jdbc = jdbc;
        this.cipher = cipher;
        this.wechat = wechat;
    }

    @Override
    public WechatClient requireWechatClient(ClientDeployment clientDeployment) {
        if (!access.isCurrent(clientDeployment)
                || clientDeployment.platform() != ClientPlatform.WECHAT_MINI_PROGRAM) {
            throw new AccessDeniedException("Managed WeChat deployment required");
        }

        var credential = jdbc.sql("""
                SELECT w.app_id, w.app_secret FROM wechat_credential w
                JOIN client_deployment d ON d.id = w.deployment_id
                WHERE d.id = ? AND d.biz_id = ? AND d.enabled
                """)
                .params(clientDeployment.id(), clientDeployment.bizId())
                .query((rs, row) -> {
                    String appId = rs.getString("app_id");
                    String context = DeploymentRepository.context(clientDeployment.id(), appId);
                    return new WechatCredential(
                            appId,
                            cipher.decrypt(context, rs.getBytes("app_secret")));
                })
                .optional()
                .orElseThrow(ResourceNotFoundException::new);

        return wechat.client(credential);
    }
}

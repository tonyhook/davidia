package com.addavidia.platform.core.app;

import com.addavidia.platform.core.auth.TenantScope;
import com.addavidia.platform.core.crypto.SecretCipher;
import com.addavidia.platform.core.error.InvalidInputException;
import com.addavidia.platform.core.wechat.WechatApi;
import com.addavidia.platform.core.error.ResourceNotFoundException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionTemplate;

@Service
class WechatClientService {
    private final TenantAppService apps;
    private final AppClientRepository clients;
    private final WechatClientRepository wechat;
    private final WechatApi api;
    private final SecretCipher cipher;
    private final TransactionTemplate transactions;

    WechatClientService(
            TenantAppService apps,
            AppClientRepository clients,
            WechatClientRepository wechat,
            WechatApi api,
            SecretCipher cipher,
            TransactionTemplate transactions) {
        this.apps = apps;
        this.clients = clients;
        this.wechat = wechat;
        this.api = api;
        this.cipher = cipher;
        this.transactions = transactions;
    }

    AppClient register(TenantScope scope, long appId, AppClient.Register input) {
        if (input.clientType() == null) {
            throw new InvalidInputException();
        }
        String name = TenantAppService.validName(input.name());
        apps.get(scope, appId);
        api.verify(input.wechatAppId(), input.appSecret());

        return transactions.execute(status -> {
            long id = clients.insert(scope, appId, name, input.clientType())
                    .orElseThrow(ResourceNotFoundException::new);
            wechat.insert(id,
                    input.wechatAppId(),
                    cipher.encrypt(input.wechatAppId(), input.appSecret()));
            return clients.findById(scope, appId, id)
                    .orElseThrow(ResourceNotFoundException::new);
        });
    }

    void replace(TenantScope scope, long appId, long clientId, String secret) {
        var client = clients.findById(scope, appId, clientId)
                .orElseThrow(ResourceNotFoundException::new);
        api.verify(client.wechatAppId(), secret);

        transactions.executeWithoutResult(status -> wechat
                .replace(scope, appId, clientId, cipher.encrypt(client.wechatAppId(), secret)));
    }
}

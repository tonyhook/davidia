package cc.tonyhook.davidia.core.client;

import static cc.tonyhook.davidia.core.error.InvalidInputException.require;

import java.util.List;
import java.util.Set;
import java.util.function.LongSupplier;

import cc.tonyhook.davidia.core.client.ClientDeploymentManagement.CreateClientDeployment;
import cc.tonyhook.davidia.core.client.ClientDeploymentManagement.ClientDeploymentDetails;
import cc.tonyhook.davidia.core.client.ClientDeploymentManagement.EditClientDeployment;
import cc.tonyhook.davidia.core.client.ClientDeploymentManagement.ReplaceWechatAppSecret;
import cc.tonyhook.davidia.core.error.InvalidInputException;
import cc.tonyhook.davidia.core.error.ResourceConflictException;
import cc.tonyhook.davidia.core.plugin.Client;
import cc.tonyhook.davidia.core.plugin.ClientPlatform;
import cc.tonyhook.davidia.wechat.WechatCredential;
import cc.tonyhook.davidia.wechat.WechatException;
import cc.tonyhook.davidia.wechat.WechatService;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;

@Service
class ClientDeploymentService {
    private final ClientDeploymentRepository deployments;
    private final WechatService wechat;
    private final TransactionTemplate writes;

    ClientDeploymentService(
            ClientDeploymentRepository deployments,
            WechatService wechat,
            PlatformTransactionManager transactions) {
        this.deployments = deployments;
        this.wechat = wechat;
        writes = new TransactionTemplate(transactions);
    }

    List<Client> clients(long bizId) {
        return List.copyOf(deployments.clients(bizId).values());
    }

    @Transactional(readOnly = true)
    public List<ClientDeploymentDetails> list(long bizId) {
        return deployments.findAll(bizId);
    }

    ClientDeploymentDetails create(long bizId, CreateClientDeployment input) {
        validate(input.name(), input.tenantIds());
        require(input.clientSlug() != null && input.platform() != null);

        Client client = deployments.clients(bizId).get(input.clientSlug());
        require(client != null && client.platforms().contains(input.platform()));

        if (input.platform() == ClientPlatform.WECHAT_MINI_PROGRAM) {
            verifyWechatCredential(input.appId(), input.appSecret());
        } else {
            require(input.appId() == null && input.appSecret() == null);
        }

        return save(bizId, () -> deployments.insert(bizId, input));
    }

    ClientDeploymentDetails update(long bizId, long id, EditClientDeployment input) {
        validate(input.name(), input.tenantIds());
        require(input.enabled() != null && input.version() != null);

        return save(bizId, () -> {
            deployments.update(bizId, id, input);
            return id;
        });
    }

    ClientDeploymentDetails replaceWechatAppSecret(
            long bizId,
            long id,
            ReplaceWechatAppSecret input) {
        require(input.version() != null);

        String appId = deployments.wechatAppId(bizId, id);
        verifyWechatCredential(appId, input.appSecret());

        return save(bizId, () -> {
            deployments.replaceWechatAppSecret(bizId,
                    id,
                    input.version(),
                    appId,
                    input.appSecret());
            return id;
        });
    }

    private static void validate(String name, Set<Long> tenantIds) {
        require(name != null && !name.isBlank() && name.length() <= 128);
        require(tenantIds != null && !tenantIds.isEmpty());
        require(tenantIds.stream().noneMatch(id -> id == null));
    }

    private void verifyWechatCredential(String appId, String appSecret) {
        try {
            wechat.verify(new WechatCredential(appId, appSecret));
        } catch (IllegalArgumentException e) {
            throw new InvalidInputException();
        } catch (WechatException e) {
            if (e.code() != null && Set.of(40001, 40013, 40125).contains(e.code())) {
                throw new InvalidInputException();
            }
            throw e;
        }
    }

    private ClientDeploymentDetails save(long bizId, LongSupplier write) {
        try {
            return writes.execute(status -> deployments.get(bizId, write.getAsLong()));
        } catch (DuplicateKeyException e) {
            throw new ResourceConflictException();
        }
    }
}

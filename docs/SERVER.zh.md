# 1. 简介
本文介绍 Davidia 项目的服务器配置，涵盖操作系统选型、运行环境搭建和安全基线。

# 2. 操作系统
本指南适用于 Ubuntu Server 26.04.1 LTS。

## 2.1 安装
使用默认安装设置，选择密码或 SSH 密钥对进行 SSH 身份验证。安装时创建用户 `davidia`，将其主目录设为 `/home/davidia`，并授予 sudo 权限。以下命令均以该用户身份执行，包括安装 acme.sh 和管理证书的命令。

## 2.2 系统更新
安装完成后，将系统软件包更新至最新可用版本。

```bash
sudo apt update && sudo apt upgrade -y && sudo apt autoremove -y
```

## 2.3 时区配置
将系统时区设为 UTC，使不同地区的服务使用一致的时间戳。

```bash
sudo timedatectl set-timezone UTC
sudo timedatectl set-local-rtc 0
```

## 2.4 内核网络参数调优
创建 `/etc/sysctl.d/99-davidia-tuning.conf`，设置以下内核参数，以支持常规服务和高并发负载。

```ini
kernel.printk = 5
net.core.somaxconn = 65535
net.ipv4.tcp_max_syn_backlog = 65535
net.core.netdev_max_backlog = 16384
net.ipv4.ip_local_port_range = 10240 65535
net.ipv4.tcp_slow_start_after_idle = 0
net.ipv4.tcp_tw_reuse = 2
```

- **应用内核参数**

```bash
sudo sysctl --system
```

# 3. 运行环境
应用依赖 JDK、MySQL、Redis 和 Nginx。

## 3.1 安装软件包
从 Ubuntu 软件仓库安装 OpenJDK 25、MySQL、Redis 和 Nginx。

```bash
sudo apt install -y openjdk-25-jdk mysql-server redis-server nginx
```

## 3.2 MySQL 配置
- **连接 MySQL**
  全新安装的 MySQL 8.4 默认允许通过 Unix 套接字验证本机 root 身份，无需输入 MySQL 密码。

```bash
sudo mysql
```

- **设置 root 密码**

  执行命令前，请将占位符替换为未在其他地方使用的强密码。

```sql
ALTER USER 'root'@'localhost' IDENTIFIED WITH caching_sha2_password BY 'REPLACE_WITH_A_STRONG_PASSWORD';
EXIT;
```

- **验证密码登录**

```bash
mysql -u root -p
```

### 业务库与账号

Core 沿用自己的配置。每个插件从进程工作目录下的 `conf/plugins/<slug>.yml` 读取可选配置。可通过宿主的 `davidia.plugin-config-directory` 指定目录。限制配置文件的读取权限，并确保 JVM 临时目录有空间解包插件。以下是 `conf/plugins/reading-room.yml` 的示例。

```yaml
spring:
  datasource:
    url: jdbc:mysql://localhost:3306/reading_room
    username: reading_room
    password: CHANGE_ME
    hikari:
      maximum-pool-size: 5
  flyway:
    table: flyway_history_reading_room
  data:
    redis:
      host: localhost
      database: 4
```

运维决定是否分库分账号，宿主不检查地址和用户名是否重复。共用库时协调表名、迁移历史、Redis 键空间和授权。需要强隔离时使用独立账号并验证权限。迁移失败会让该插件不可用。修复后重启。升级前备份数据及迁移历史并核对版本与校验值。平台不自动搬迁或清库。

## 3.3 Redis 配置
关闭自动生成 RDB 磁盘快照的功能，并将更改写入配置文件。

```bash
sudo redis-cli config set save ""
sudo redis-cli config rewrite
```

## 3.4 证书配置
自动完成 DNS-01 验证的方式取决于 DNS 服务商。以下以阿里云 DNS 为例。

- **配置 DNS 授权**
  - **创建 RAM 用户**。登录[阿里云 RAM 控制台](https://ram.console.aliyun.com/users)并创建用户。在访问方式中选择永久 AccessKey，妥善保存生成的 AccessKey ID 和 AccessKey Secret。
  - **授予权限**。为新建的 RAM 用户授予 `AliyunDNSFullAccess` 权限策略。
  - **设置环境变量**

```bash
export Ali_Key="AccessKey_ID"
export Ali_Secret="AccessKey_Secret"
```

- **安装 acme.sh**

```bash
curl https://get.acme.sh | sh -s email=my@example.com
source ~/.bashrc
acme.sh --upgrade --auto-upgrade
```

- **创建证书目录**

```bash
sudo mkdir -p /etc/nginx/ssl
sudo chown -R davidia:www-data /etc/nginx/ssl
sudo chmod 750 /etc/nginx/ssl
```

- **允许免密重载 Nginx**
  如果以普通用户（如 `davidia`）运行 acme.sh，请允许该用户通过 sudo 免密重载 Nginx，以便在证书自动续期后加载新证书。

```bash
echo "davidia ALL=(root) NOPASSWD: /usr/bin/systemctl reload nginx" | sudo tee /etc/sudoers.d/acme-nginx-reload
sudo chmod 440 /etc/sudoers.d/acme-nginx-reload
sudo visudo -c
```

- **配置 DNS CAA 记录**
  通过 ZeroSSL 申请证书时，在 DNS 区域顶点（主机记录 `@`）添加以下 CAA 记录，授权 Sectigo 签发该域名的证书及其通配符证书。

  | 主机记录 | 类型 | 值 |
  | :--- | :--- | :--- |
  | `@` | `CAA` | `0 issue "sectigo.com"` |
  | `@` | `CAA` | `0 issuewild "sectigo.com"` |

  *如果更换 acme.sh 使用的证书颁发机构，请同步更新 CAA 记录。例如，切换到 Let's Encrypt 时，将上述记录中的 `sectigo.com` 改为 `letsencrypt.org`。*

- **申请通配符证书**

```bash
acme.sh --issue --dns dns_ali \
  -d addavidia.com \
  -d "*.addavidia.com" \
  --keylength ec-384
```

- **安装证书**

```bash
acme.sh --install-cert -d addavidia.com --ecc \
  --key-file /etc/nginx/ssl/addavidia.com.key \
  --fullchain-file /etc/nginx/ssl/addavidia.com.crt \
  --reloadcmd "sudo systemctl reload nginx"
```

- **部署到阿里云 CDN（可选）**
  如需将证书部署到阿里云 CDN，请为用于 DNS 验证的 RAM 用户授予 `AliyunCDNFullAccess` 权限策略。部署钩子会复用该用户的 `Ali_Key` 和 `Ali_Secret`。填入证书覆盖的 CDN 加速域名，多个域名用空格分隔。

```bash
export DEPLOY_ALI_CDN_DOMAIN="cdn1.addavidia.com cdn2.addavidia.com"
acme.sh --deploy -d addavidia.com --ecc --deploy-hook ali_cdn
```

  检查输出，逐一确认各域名均有部署成功提示。acme.sh 会保存域名列表，并在证书续期后再次运行部署钩子。

## 3.5 Nginx 配置
以下配置采用 [TLSRef TLS 配置工具](https://configurator.tlsref.org/)推荐的 **Intermediate** 方案，并拆分为多个文件，便于托管多个站点。

- **清理 Nginx 默认设置**
  删除 Ubuntu 默认站点的符号链接，并注释掉 `/etc/nginx/nginx.conf` 中默认的 `ssl_protocols` 和 `ssl_prefer_server_ciphers`，避免与 `00-tls-baseline.conf` 中的指令重复。

```bash
sudo rm -f /etc/nginx/sites-enabled/default
sudo sed -i -E 's/^([[:space:]]*)(ssl_protocols|ssl_prefer_server_ciphers)/\1# \2/' /etc/nginx/nginx.conf
```

- **全局 TLS 基线**（`/etc/nginx/conf.d/00-tls-baseline.conf`）

```nginx
# TLSRef v6.0 Intermediate + Post-Quantum Hybrid Key Exchange (OpenSSL 3.5.5+)
ssl_protocols TLSv1.2 TLSv1.3;
ssl_ecdh_curve X25519MLKEM768:X25519:prime256v1:secp384r1;
ssl_ciphers ECDHE-ECDSA-AES128-GCM-SHA256:ECDHE-RSA-AES128-GCM-SHA256:ECDHE-ECDSA-AES256-GCM-SHA384:ECDHE-RSA-AES256-GCM-SHA384:ECDHE-ECDSA-CHACHA20-POLY1305:ECDHE-RSA-CHACHA20-POLY1305;
ssl_prefer_server_ciphers off;

ssl_session_timeout 1d;
ssl_session_cache shared:MozSSL:10m;
```

- **WebSocket 连接请求头**（`/etc/nginx/conf.d/00-websocket-map.conf`）

```nginx
map $http_upgrade $connection_upgrade {
    default upgrade;
    ''      close;
}
```

- **默认 HTTP 和 HTTPS 站点**（`/etc/nginx/conf.d/01-default-server.conf`）
  默认 HTTP 站点将请求重定向到 HTTPS。默认 HTTPS 站点拒绝无法识别的主机名发起的握手。每个 QUIC 监听地址只配置一次 `reuseport`。

```nginx
server {
    listen 80 default_server;
    listen [::]:80 default_server;

    return 308 https://$host$request_uri;
}

server {
    listen 443 ssl default_server;
    listen [::]:443 ssl default_server;
    listen 443 quic reuseport default_server;
    listen [::]:443 quic reuseport default_server;

    ssl_reject_handshake on;
}
```

- **安全响应头配置片段**（`/etc/nginx/snippets/security-headers.conf`）

```nginx
# Advertise HTTP/3 (QUIC) support
add_header Alt-Svc 'h3=":443"; ma=86400' always;

# Enforce HSTS
add_header Strict-Transport-Security "max-age=63072000; includeSubDomains" always;
```

- **共用代理请求头**（`/etc/nginx/snippets/proxy-headers.conf`）

```nginx
proxy_set_header Host $host;
proxy_set_header X-Real-IP $remote_addr;
proxy_set_header X-Forwarded-For $proxy_add_x_forwarded_for;
proxy_set_header X-Forwarded-Proto $scheme;
```

- **应用站点配置**（`/etc/nginx/conf.d/app.conf`）

  首次部署时创建此文件。将 `server_name` 设为应用域名，将 `location /` 中的 `proxy_pass` 设为后端地址。如果需要允许任意来源跨域访问 `/public-api/`，再取消对应示例的注释并设置其后端地址。添加其他站点时，将 server 块复制到独立的 `.conf` 文件中。`reuseport` 只需在默认站点配置中指定。

登录前资源按域名隔离。所有站点都要保留 Host。以下缓存区在 http 上下文中只声明一次，每个站点可使用同一缓存区。示例按后端响应头缓存公开登录插画，有效期为一天。域名停用后，已缓存的公开图片仍可能在有效期内可读。

```nginx
# /etc/nginx/conf.d/02-login-cache.conf
proxy_cache_path /var/lib/nginx/davidia levels=1:2 keys_zone=login_art:10m max_size=256m inactive=30d;
```

```nginx
server {
    listen 443 ssl;
    listen [::]:443 ssl;
    listen 443 quic;
    listen [::]:443 quic;
    http2 on;

    # Application domain name
    server_name app.addavidia.com;

    # Wildcard certificate paths
    ssl_certificate /etc/nginx/ssl/addavidia.com.crt;
    ssl_certificate_key /etc/nginx/ssl/addavidia.com.key;

    include /etc/nginx/snippets/security-headers.conf;

    # Optional. Requires 02-login-cache.conf.
    location = /branding/login.jpg {
        include /etc/nginx/snippets/proxy-headers.conf;
        proxy_set_header Cookie "";
        proxy_set_header Authorization "";
        proxy_cache login_art;
        proxy_cache_key "$scheme://$host$request_uri";
        proxy_cache_lock on;
        proxy_pass http://127.0.0.1:8080;
    }

    location / {
        proxy_pass http://127.0.0.1:8080;
        proxy_http_version 1.1;
        include /etc/nginx/snippets/proxy-headers.conf;

        # Forward WebSocket upgrade requests
        proxy_set_header Upgrade $http_upgrade;
        proxy_set_header Connection $connection_upgrade;

        # Forward SSE events as they arrive
        proxy_buffering off;
    }

    # Optional CORS example. This location defines its own add_header,
    # so include the shared security headers here as well.
    # location /public-api/ {
    #    proxy_pass http://127.0.0.1:8080;
    #    proxy_http_version 1.1;
    #    include /etc/nginx/snippets/proxy-headers.conf;

    #    # Forward WebSocket upgrade requests
    #    proxy_set_header Upgrade $http_upgrade;
    #    proxy_set_header Connection $connection_upgrade;

    #    # Forward SSE events as they arrive
    #    proxy_buffering off;
    #    include /etc/nginx/snippets/security-headers.conf;
    #    add_header Access-Control-Allow-Origin "*" always;
    # }
}
```

- **检查配置并重载 Nginx**

```bash
sudo nginx -t && sudo systemctl reload nginx
```

## 3.6 SSL/TLS 安全评估
使用 [Qualys SSL Labs 服务器测试](https://www.ssllabs.com/ssltest/)检查公网域名的证书链、支持的协议和 HSTS 策略，目标评级为 **A+**。如果域名已接入 CDN，测试评估的是 CDN 边缘节点的 TLS 配置。

## 3.7 Rust 工具链配置（可选）
如需在服务器上编译应用，请安装 Rust 工具链。依赖系统 OpenSSL 库的项目可以使用 `libssl-dev` 提供的开发文件。

- **安装软件包**

```bash
sudo apt install -y rustup build-essential pkg-config libssl-dev
```

- **初始化稳定版工具链**

```bash
rustup default stable
```

如果生成的二进制文件将在本机运行，可使用 `RUSTFLAGS="-C target-cpu=native" cargo build --release` 启用针对本机 CPU 的优化。

# 4. 应用服务配置

## 4.1 创建 systemd 服务单元

交付的 `davidia.jar` 已包含管理后台和选定的插件。Nginx 将页面和 API 请求转发到同一个服务。

将应用 JAR 文件和 `application.yml` 复制到 `/home/davidia`，确保 `davidia` 用户对两个文件均有读取权限。按以下内容创建 `/etc/systemd/system/davidia.service`，并将 `ExecStart` 中的 JAR 文件名改为实际名称。

```ini
[Unit]
Description=Davidia Application Service
After=network-online.target mysql.service redis-server.service
Wants=network-online.target
PartOf=mysql.service
StartLimitIntervalSec=60
StartLimitBurst=10

[Service]
User=davidia
Group=davidia
WorkingDirectory=/home/davidia

# High-concurrency resource limits and OOM protection
LimitNOFILE=200000
TasksMax=infinity
OOMScoreAdjust=-500

# Java runtime command (or replace with a compiled binary path such as /home/davidia/davidia-serving)
ExecStart=/usr/bin/java -Xmx8192m -Dspring.config.location=/home/davidia/application.yml -jar /home/davidia/davidia.jar

SuccessExitStatus=143
Restart=always
RestartSec=5

[Install]
WantedBy=multi-user.target
```

## 4.2 启用并启动服务
重新加载 systemd 配置，将服务设为开机自启并立即启动。

```bash
sudo systemctl daemon-reload
sudo systemctl enable --now davidia.service
```

## 4.3 首次开通

在服务配置中指定 `davidia.global-host`，填写 Core 入口的主机名，不含协议和端口。反向代理需保留请求的 Host。独立部署的应用使用各自的数据库、Redis 会话空间和工作目录。首次启动前配置数据库凭证，确认工作目录可写。未指定初始密码时，通过服务账号读取工作目录中的 `conf/initial_admin_password`，妥善保管后移除文件。

使用全局管理员在 Core 入口为已安装的插件创建业务域。每个插件最多对应一个业务域。配置相应的 DNS、证书和反向代理。应用不会自动注册域名。生成品牌素材是可选功能，配置 Gemini 密钥前应确认业务描述可发送给外部服务。

## 4.4 托管凭据的加密密钥

使用托管微信凭据时，将 `davidia.secret-key-file` 指向仓库外的密钥文件，内容为 32 个安全随机字节的 Base64 编码。限制文件读取权限，另行备份。共享数据库的所有实例使用同一密钥。客户端公开的 `deployment_key` 不能用于加密。

首次成功写入凭据时，数据库记录加密密钥的指纹。缺少文件或指纹不符时，先恢复原密钥。不要覆盖密钥文件或清空指纹。更换微信 AppSecret 不需要更换加密密钥。恢复数据库时也要验证备份密钥能够解密已有凭据。

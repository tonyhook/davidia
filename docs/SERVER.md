# 1. Introduction
This document outlines the server configuration for the Davidia project, covering operating system selection, runtime environment setup, and security baselines.

# 2. Operating System
This guide targets Ubuntu Server 26.04.1 LTS.

## 2.1 Installation
Proceed with the default installation settings. Configure SSH authentication using either a password or an SSH key pair. Create a user named `davidia` with a home directory at `/home/davidia` and sudo access during installation. Run the commands below as this user, including the acme.sh installation and certificate commands.

## 2.2 System Updates
After installation, update all system packages to their latest versions:

```bash
sudo apt update && sudo apt upgrade -y && sudo apt autoremove -y
```

## 2.3 Time Zone Configuration
Set the system time zone to UTC to ensure consistent timestamps across multi-region services:

```bash
sudo timedatectl set-timezone UTC
sudo timedatectl set-local-rtc 0
```

## 2.4 Kernel Network Tuning
Configure kernel network parameters to support both standard services and high-concurrency workloads. Create `/etc/sysctl.d/99-davidia-tuning.conf`:

```ini
kernel.printk = 5
net.core.somaxconn = 65535
net.ipv4.tcp_max_syn_backlog = 65535
net.core.netdev_max_backlog = 16384
net.ipv4.ip_local_port_range = 10240 65535
net.ipv4.tcp_slow_start_after_idle = 0
net.ipv4.tcp_tw_reuse = 2
```

- **Apply Kernel Parameters**

```bash
sudo sysctl --system
```

# 3. Runtime Environment
The application stack requires JDK, MySQL, Redis, and Nginx.

## 3.1 Package Installation
Install OpenJDK 25, MySQL, Redis, and Nginx from the Ubuntu repositories.

```bash
sudo apt install -y openjdk-25-jdk mysql-server redis-server nginx
```

## 3.2 MySQL Configuration
- **Connect to MySQL**
  By default, a fresh installation of MySQL 8.4 allows root login via Unix socket authentication without a password:

```bash
sudo mysql
```

- **Set a Root Password**

  Replace the placeholder below with a unique, strong password before running the command.

```sql
ALTER USER 'root'@'localhost' IDENTIFIED WITH caching_sha2_password BY 'REPLACE_WITH_A_STRONG_PASSWORD';
EXIT;
```

- **Verify Password Authentication**

```bash
mysql -u root -p
```

### Business databases and accounts

Core keeps its own configuration. Each plugin reads an optional `conf/plugins/<slug>.yml` relative to the working directory. Override the directory with the host setting `davidia.plugin-config-directory`. Restrict access to configuration files and provide writable space in the JVM temporary directory for unpacking. For example, create `conf/plugins/reading-room.yml`.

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

Operators choose databases and credentials. The host permits repeated addresses and usernames. Coordinate table names, history tables, Redis key spaces and grants on shared infrastructure. For strict isolation use separate accounts and verify grants. Failed migrations leave that plugin unavailable. Correct the issue and restart. Back up data and migration history and check versions and checksums before upgrading. The platform never moves or clears data automatically.

## 3.3 Redis Configuration
Disable RDB disk persistence snapshots and persist the change to the configuration file:

```bash
sudo redis-cli config set save ""
sudo redis-cli config rewrite
```

## 3.4 Certificate Configuration
Automated DNS-01 verification depends on your DNS provider. The following instructions use Alibaba Cloud DNS as an example.

- **Configure DNS Authorization**
  - **Create a RAM Sub-user**: Log in to the [Alibaba Cloud RAM Console](https://ram.console.aliyun.com/users) and create a new user. Under **Access Mode**, select **Permanent AccessKey**, then securely save the generated AccessKey ID and AccessKey Secret.
  - **Grant Permissions**: Attach the `AliyunDNSFullAccess` policy to the newly created RAM user.
  - **Export Environment Variables**:

```bash
export Ali_Key="AccessKey_ID"
export Ali_Secret="AccessKey_Secret"
```

- **Install acme.sh**

```bash
curl https://get.acme.sh | sh -s email=my@example.com
source ~/.bashrc
acme.sh --upgrade --auto-upgrade
```

- **Create the Certificate Directory**

```bash
sudo mkdir -p /etc/nginx/ssl
sudo chown -R davidia:www-data /etc/nginx/ssl
sudo chmod 750 /etc/nginx/ssl
```

- **Configure Passwordless Sudo for Nginx Reloads**
  If running as a non-root user (e.g., `davidia`), grant permission to reload Nginx without a password prompt during automated certificate renewals:

```bash
echo "davidia ALL=(root) NOPASSWD: /usr/bin/systemctl reload nginx" | sudo tee /etc/sudoers.d/acme-nginx-reload
sudo chmod 440 /etc/sudoers.d/acme-nginx-reload
sudo visudo -c
```

- **Configure DNS CAA Records**
  For issuance through ZeroSSL, add the following CAA records at the zone apex to authorize Sectigo to issue certificates for the domain and its wildcard names.

  | Host | Type | Value |
  | :--- | :--- | :--- |
  | `@` | `CAA` | `0 issue "sectigo.com"` |
  | `@` | `CAA` | `0 issuewild "sectigo.com"` |

  *(Note: If you switch `acme.sh` to another CA such as Let's Encrypt, update these values to `letsencrypt.org` accordingly.)*

- **Issue the Wildcard Certificate**

```bash
acme.sh --issue --dns dns_ali \
  -d addavidia.com \
  -d "*.addavidia.com" \
  --keylength ec-384
```

- **Install the Certificate**

```bash
acme.sh --install-cert -d addavidia.com --ecc \
  --key-file /etc/nginx/ssl/addavidia.com.key \
  --fullchain-file /etc/nginx/ssl/addavidia.com.crt \
  --reloadcmd "sudo systemctl reload nginx"
```

- **Deploy to Alibaba Cloud CDN (Optional)**
  To deploy the certificate to Alibaba Cloud CDN, grant the `AliyunCDNFullAccess` policy to the RAM user configured for DNS validation. The deploy hook reuses its `Ali_Key` and `Ali_Secret`. List the CDN hostnames covered by the certificate, separated by spaces.

```bash
export DEPLOY_ALI_CDN_DOMAIN="cdn1.addavidia.com cdn2.addavidia.com"
acme.sh --deploy -d addavidia.com --ecc --deploy-hook ali_cdn
```

  Check the output for a successful deployment message for each hostname. acme.sh saves the hostname list and runs the deployment hook again after renewal.

## 3.5 Nginx Configuration
This configuration follows the **Intermediate** profile recommended by the [TLSRef TLS Configurator](https://configurator.tlsref.org/), modularized for multi-site hosting.

- **Clean Up Default Nginx Settings**
  Remove the default Ubuntu site symlink and comment out the default `ssl_protocols` and `ssl_prefer_server_ciphers` directives in `/etc/nginx/nginx.conf` to prevent duplicate directive errors with `00-tls-baseline.conf`:

```bash
sudo rm -f /etc/nginx/sites-enabled/default
sudo sed -i -E 's/^([[:space:]]*)(ssl_protocols|ssl_prefer_server_ciphers)/\1# \2/' /etc/nginx/nginx.conf
```

- **Global TLS Baseline** (`/etc/nginx/conf.d/00-tls-baseline.conf`)

```nginx
# TLSRef v6.0 Intermediate + Post-Quantum Hybrid Key Exchange (OpenSSL 3.5.5+)
ssl_protocols TLSv1.2 TLSv1.3;
ssl_ecdh_curve X25519MLKEM768:X25519:prime256v1:secp384r1;
ssl_ciphers ECDHE-ECDSA-AES128-GCM-SHA256:ECDHE-RSA-AES128-GCM-SHA256:ECDHE-ECDSA-AES256-GCM-SHA384:ECDHE-RSA-AES256-GCM-SHA384:ECDHE-ECDSA-CHACHA20-POLY1305:ECDHE-RSA-CHACHA20-POLY1305;
ssl_prefer_server_ciphers off;

ssl_session_timeout 1d;
ssl_session_cache shared:MozSSL:10m;
```

- **WebSocket Connection Header** (`/etc/nginx/conf.d/00-websocket-map.conf`)

```nginx
map $http_upgrade $connection_upgrade {
    default upgrade;
    ''      close;
}
```

- **Default HTTP and HTTPS Servers** (`/etc/nginx/conf.d/01-default-server.conf`)
  The default HTTP server redirects requests to HTTPS. The default HTTPS server rejects handshakes for unrecognized hostnames. Specify `reuseport` only once per QUIC listening address.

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

- **Security Headers Snippet** (`/etc/nginx/snippets/security-headers.conf`)

```nginx
# Advertise HTTP/3 (QUIC) support
add_header Alt-Svc 'h3=":443"; ma=86400' always;

# Enforce HSTS
add_header Strict-Transport-Security "max-age=63072000; includeSubDomains" always;
```

- **Shared Proxy Headers** (`/etc/nginx/snippets/proxy-headers.conf`)

```nginx
proxy_set_header Host $host;
proxy_set_header X-Real-IP $remote_addr;
proxy_set_header X-Forwarded-For $proxy_add_x_forwarded_for;
proxy_set_header X-Forwarded-Proto $scheme;
```

- **Application Site Configuration** (`/etc/nginx/conf.d/app.conf`)

  Create this file during the initial deployment. Set `server_name` to the application hostname and set `proxy_pass` in `location /` to the backend address. Enable the commented `/public-api/` example only if that path should allow cross-origin access from any origin, and set its backend address when enabling it. For additional sites, copy the server block to a separate `.conf` file. Keep `reuseport` in the default server configuration.

Preserve Host for every site. Declare this optional cache zone once in the http context and share it across sites. The example caches the public login illustration for up to one day. Cached images may remain available after a domain is disabled until they expire.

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

- **Validate and Reload Nginx**

```bash
sudo nginx -t && sudo systemctl reload nginx
```

## 3.6 SSL/TLS Security Assessment
Run the [Qualys SSL Labs Server Test](https://www.ssllabs.com/ssltest/) against the public hostname. Review the certificate chain, supported protocols, and HSTS policy, and aim for an **A+** rating. For a hostname served by a CDN, the test assesses the TLS configuration at the CDN edge.

## 3.7 Rust Toolchain Configuration (Optional)
Install the Rust toolchain on the server to build the application locally. Projects that link against the system OpenSSL library can use the development files provided by `libssl-dev`.

- **Install Packages**

```bash
sudo apt install -y rustup build-essential pkg-config libssl-dev
```

- **Initialize the Stable Toolchain**

```bash
rustup default stable
```

For a binary that will run on this server, use `RUSTFLAGS="-C target-cpu=native" cargo build --release` to enable optimizations for its CPU.

# 4. Application Service Configuration

## 4.1 Create the systemd Service Unit

The supplied `davidia.jar` includes the admin console and the selected plugins. Nginx forwards both page and API requests to the service.

Copy the application JAR and `application.yml` to `/home/davidia` and make both files readable by the `davidia` user. Create `/etc/systemd/system/davidia.service` with the configuration below and update `ExecStart` to match the JAR filename.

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

## 4.2 Enable and Start the Service
Reload the systemd manager configuration, enable the service to start on boot, and start it immediately:

```bash
sudo systemctl daemon-reload
sudo systemctl enable --now davidia.service
```

## 4.3 Initial provisioning

Set `davidia.global-host` to the Core hostname without a scheme or port. Preserve the request Host at the reverse proxy. Give independent deployments separate databases, Redis session spaces and working directories. Configure database credentials and check that the working directory is writable. If no initial password is supplied, use the service account to read `conf/initial_admin_password` in the working directory. Store the password securely and remove the file.

In Core, sign in as the global administrator and select an installed plugin for each new domain. Each plugin can serve one domain per deployment. Configure DNS, certificates and proxy routes separately. Artwork generation is optional. Before configuring a Gemini key, confirm that domain descriptions may be sent to the service.

## 4.4 Encryption key for managed credentials

For managed WeChat credentials, set `davidia.secret-key-file` to a file outside the repository containing 32 cryptographically random bytes encoded as Base64. Restrict read access and back up the file separately. All instances sharing a database use the same key. Never use the public client `deployment_key` for encryption.

The first committed credential write records the encryption key fingerprint in the database. If the file is missing or the fingerprint differs, restore the original key. Do not overwrite the file or clear the fingerprint. Replacing a WeChat AppSecret does not require changing the encryption key. When restoring the database, verify that the backed-up key decrypts existing credentials.

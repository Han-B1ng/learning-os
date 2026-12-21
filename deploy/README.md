# Learning OS 生产发布

PR 检查运行前后端测试和镜像构建。合入 `main` 后，CI 发布两套 GHCR 镜像，生产发布由 `Deploy production` 手动触发。生产使用 `sha-<7位提交>` 标签。

## 首次部署前

1. 通过已有 SSH 通道检查目标机器的 `uname -m`、`free -h`、`df -h /`、`docker version`、`docker compose version`、`ss -lntp`。检查现有 `80/443` 入口、站点配置、证书续签方式和空闲的回环端口。发布账号须能运行 Docker 并拥有部署目录。GitHub Runner 必须能访问该 SSH 入口。若使用 Tailscale，给此仓库的 `production` 环境配置 OIDC 联合身份及部署专用标签，通过 Tailnet 规则仅放行该标签到目标服务器的 SSH 端口。把客户端 ID、audience 和标签分别设为 Production Environment 的 `PRODUCTION_TAILSCALE_CLIENT_ID`、`PRODUCTION_TAILSCALE_AUDIENCE` 和 `PRODUCTION_TAILSCALE_TAG` 变量。
2. 从服务器测试 GHCR。对 `https://ghcr.io/v2/` 的快速 `401` 表明 HTTPS 可达。首批镜像发布后，实测两个对应架构的镜像能否在发布超时内拉取。远端直拉失败时，发布工作流使用 Runner 拉取、压缩并经 SSH 导入。
3. 在已授权的 Supabase SQL 会话中核对真实空间及其主人。若存在多个主人，按已知工作区逐一核对。将目标用户 UUID 填入生产 `OWNER_USER_ID`，并确认旧工作区和预期数据都属于该用户。

   ```sql
   SELECT id, name, owner_user_id
   FROM public.workspaces
   WHERE deleted_at IS NULL
   ORDER BY id;
   ```

4. 在服务器创建 `/opt/learning-os`，按 [.env.example](.env.example) 创建部署账号所有、权限为 `0600` 的 `.env`。使用 `openssl rand -hex 32` 生成独立的 `AUTH_JWT_SECRET`（至少 32 位，稳定保管，修改会使既有会话失效）；首次空库部署可设置一次性的 `AUTH_BOOTSTRAP_ADMIN_PASSWORD`（例如 `openssl rand -hex 18`），管理员登录后改密即可清空该环境变量（已有 `password_hash` 时环境变量绝不参与登录校验，也不会覆盖已修改的密码）。如需启用 Notion 等外部集成的 `AES-256-GCM` 凭据加密，可额外配置 `INTEGRATION_ENCRYPTION_KEY`（例如 `openssl rand -base64 32`，留空不影响基础启动，更换会导致既有加密凭据需重新绑定）。服务器仅保存 `learning_os_app.<project_ref>` 的 Transaction Pooler 凭据，端口 `6543`，JDBC 参数 `sslmode=require&prepareThreshold=0`。数据库 schema 就绪后再部署，迁移在服务器外由单独授权的连接执行。
5. 使用现有入口代理接新的 HTTPS 域名。Nginx 可按 [host-site.conf.example](nginx/host-site.conf.example) 增加独立站点，先配置证书，再运行 `nginx -t` 并 reload。Caddy 可在现有 Caddyfile 添加独立域名块，`reverse_proxy 127.0.0.1:8089`，在代理块内将 `X-Real-IP` 显式覆写为 `{remote_host}` 并删除 `Forwarded`，用 `caddy validate` 检查后 reload。若入口前另有代理，先按实际拓扑配置可信代理后再使用客户端 IP。保持应用发布端口仅监听回环地址。
6. 在 GitHub 配置 `production` Environment，仅授权从 `main` 部署。套餐支持时加 Required reviewers `Han-B1ng` 并允许唯一审批人审批自己触发的发布。使用 `gh secret set --env production` 标准输入安全写入 `PRODUCTION_SSH_HOST`、`PRODUCTION_SSH_USER`、`PRODUCTION_SSH_KEY` 和 `PRODUCTION_SSH_KNOWN_HOSTS`，非默认端口另设置 `PRODUCTION_SSH_PORT`。从受信渠道取得 SSH 主机公钥并本地核对指纹。以 root 安装 `scripts/ssh-command.sh` 到 `/opt/learning-os/scripts/ssh-command.sh`，权限 `0700`，给部署专用公钥设置 `restrict,command="/opt/learning-os/scripts/ssh-command.sh"`。该密钥只能运行发布命令及传输经过审批的发布产物。服务器需有 Docker Compose、curl、python3、timeout、flock 和 tar。

## 发布和检查

在 GitHub Actions 从 `main` 手动运行 `Deploy production` 的 `deploy`，留空 `image_tag` 使用最近一次成功构建的主干版本，或指定已构建的 `sha-xxxxxxx`。查看 Actions Summary 的版本和健康检查。

使用独立域名和回环端口部署。通过外部网络完成以下线上检查。

- HTTP 应返回 `301`，HTTPS 证书应匹配发布域名。
- 未认证的 `GET /api/v1/workspaces` 应返回 `401`，`GET /api/v1/health` 应返回 `200` 且 `database` 为 `UP`。
- 浏览器通过邮箱与密码（首次部署时使用 `OWNER_EMAIL` + `AUTH_BOOTSTRAP_ADMIN_PASSWORD` 登录并建议立即修改密码）登录后，验证 `los_access_token`（`Path=/api`）与 `los_refresh_token`（`Path=/api/v1/auth`）两个 `HttpOnly` Cookie 标志，并核对原有学习空间、图谱、仪表盘、动态及“账号与安全 / 用户与邀请管理”页签。V008 迁移完成后，如使用 Supabase RLS，请重新执行 `deploy/supabase/00_init_roles_and_hardening.sql` 第 3 段为新表 `auth_refresh_sessions`、`user_invites` 启用 RLS 与角色权限。
- 用 MCP 客户端确认无令牌的请求返回 `401`，用现有授权令牌完成初始化并调用 `tools/list`，核对 19 项工具。令牌仅保留在本机受保护的客户端配置。

首次发布失败时，脚本会移除本次创建的 Learning OS 容器。上线后至少有两个不同的健康版本才可完成真实的一键回退验收。

## 回滚

在 GitHub Actions 手动运行 `Deploy production` 的 `rollback`，查看健康检查和版本是否切回。服务器在部署目录维护 `.current_tag`、`.previous_tag` 与 `release_history.log`，回滚优先使用保留在本机的镜像。置换容器的耗时与应用启动、数据库响应有关。

## 镜像分层与按需远程构建

- `backend/Dockerfile` 使用 Spring Boot 3 分层提取（`dependencies` / `spring-boot-loader` / `snapshot-dependencies` / `application`），日常业务代码变更仅更新约数百 KB 的应用层，大幅缩短构建、推送与拉取耗时。
- `frontend/Dockerfile` 通过 BuildKit 缓存挂载复用 npm 缓存（`--mount=type=cache,target=/root/.npm`）。
- 除 GitHub Actions（`push: main` 或手动 `workflow_dispatch`）外，还可使用 `deploy/scripts/remote-build.sh` 通过 SSH 调用按需 Windows/Linux 构建机，构建 `linux/amd64` 镜像并可选推送到 GHCR 或预热生产机：

构建机需要已有 Git checkout 和 Docker Linux Engine。先按本机 SSH 配置准备构建机和生产机的连接。构建脚本会检查提交是否可从 `origin/main` 到达，并在构建机上强制检出该提交，请使用专用 checkout。

```bash
export BUILDER_SSH_HOST=builder-host
export BUILDER_OS=windows
export BUILDER_REPO_DIR=D:/builds/learning-os

# 检查构建机的 Docker、Buildx、磁盘和 WSL 数据盘
./deploy/scripts/remote-build.sh --check

# 提交必须已进入 origin/main
commit_sha=$(git rev-parse HEAD)

# 加载两个镜像到构建机
./deploy/scripts/remote-build.sh --commit "$commit_sha"

# 推送 GHCR
./deploy/scripts/remote-build.sh --commit "$commit_sha" --push

# 经本机转发到生产 Docker，默认执行 docker load
./deploy/scripts/remote-build.sh --commit "$commit_sha" --seed-prod prod-host

# 兼容 ssh-command.sh 的受限部署密钥，同时推送 GHCR
./deploy/scripts/remote-build.sh --commit "$commit_sha" --push \
  --seed-prod prod-host --seed-prod-cmd load-images
```

`--seed-prod` 和 `--seed-prod-cmd` 也可用环境变量 `PROD_SEED_SSH_HOST` 和 `PROD_SEED_SSH_CMD` 设置。镜像流经本机转发。Linux 构建机在导出时压缩，Windows 构建产物在本机转发到生产机前压缩。两种方式都无需保存镜像归档。单独预热无需 GHCR 写权限，且只导入镜像。生产发布仍按上文流程执行。

`--push` 默认从本机 `gh` 获取身份和令牌，也可通过 `GHCR_USER`、`GHCR_TOKEN` 提供。令牌通过 SSH 标准输入传递，构建机在结束时清理用于推送的临时 Docker 配置。

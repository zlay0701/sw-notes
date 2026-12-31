# sw-notes

微信里随手记、桌面上整理、多端同步的极简 Markdown 笔记。完整需求见根目录 [笔记软件-开发规格书.md](笔记软件-开发规格书.md)，接口见 [docs/接口约定.md](docs/接口约定.md)。

## 目录结构

```text
apps/mobile-web/   uni-app x 蒸汽模式（小程序 / Android / Web 一套代码）
apps/desktop/      Tauri 2 桌面壳（加载 mobile-web 的 Web 构建产物）
server/            Spring Boot 3 + Java 21 后端（含 Dockerfile 与 Flyway 迁移）
docs/              接口约定与发布记录
scripts/smoke.py   后端全流程冒烟脚本
docker-compose.yml 服务端 + PostgreSQL 16 一键部署
.env.example       环境变量模板（复制为 .env 后填写，.env 不进 Git）
```

## 本地开发

1. 用 HBuilderX 5.41+ 打开 `apps/mobile-web`，在 `manifest.json` 可视化首页确认「蒸汽模式」已勾选，运行到 Web / 微信开发者工具 / Android 真机。
2. 真机调试时把 `apps/mobile-web/services/config.uts` 的 `apiBaseUrlDev` 改为电脑局域网 IP（不能用 localhost）；小程序开发阶段在开发者工具关闭域名校验。
3. 后端需 JDK 21 与 Maven 3.9+，配置环境变量 `JWT_SECRET`（至少 32 位）后执行 `mvn -f server/pom.xml spring-boot:run`。
4. Web 发行产物位于 `apps/mobile-web/unpackage/dist/build/web`，在 `apps/desktop` 运行 `npm run tauri dev` 打开桌面壳。

## 部署

```bash
cp .env.example .env   # 填写 POSTGRES_PASSWORD、JWT_SECRET 等真实值
docker compose up -d --build
curl http://127.0.0.1:8080/api/health
```

单独镜像：`docker build -t sw-notes-server ./server`，再 `docker run` 连接外部 PostgreSQL 与 R2。数据库不对外暴露端口；升级时拉新代码重跑 `docker compose up -d --build`，Flyway 自动迁移。

## 验证

后端启动后执行 `BASE_URL=http://127.0.0.1:8080 python scripts/smoke.py`，覆盖健康检查、注册、文件夹、笔记 CRUD、搜索、乐观锁冲突、插图签名、回收站、refresh 轮换与登出。

> 安全约束：所有密钥仅通过环境变量注入，禁止写入代码或提交进 Git；提交前先扫描敏感信息并采用白名单式 `git add`。

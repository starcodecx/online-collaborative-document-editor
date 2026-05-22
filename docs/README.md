# 基于 Web 的在线协同文档编辑平台

本项目是毕业设计“基于 Web 的在线协同文档编辑平台的设计与实现”的源码。系统支持文档管理、富文本协同编辑、评论批注、版本控制、权限管理、链接分享和后台管理等功能。

## 技术栈

- 前端：Vue 3、Vite、Quill 1.3.7、quill-cursors、Axios、ShareDB Client
- 主后端：Spring Boot 2.7、Spring Security、JWT、MyBatis Plus、Apache POI
- 协同服务：Node.js、Express、ShareDB、rich-text、WebSocket、sharedb-mongo
- 数据库：MySQL、MongoDB、Redis

## 项目结构

```text
backend/        Spring Boot 主业务后端
frontend/       Vue + Quill 前端
collab-server/  Node.js + ShareDB 协同编辑服务
sql/            MySQL 初始化脚本
docs/           项目说明文档
```

## 本地运行前准备

需要先启动本机服务：

- MySQL 8，数据库名默认 `collab_doc`
- MongoDB，协同库默认 `collab_doc_sharedb`
- Redis，默认 `127.0.0.1:6379`

初始化 MySQL：

```powershell
mysql --default-character-set=utf8mb4 -uroot -p -e "source C:/path/to/bishe/sql/init.sql"
```

如果缺少分享表，执行：

```sql
USE collab_doc;
SOURCE C:/path/to/bishe/sql/share_links_migration.sql;
```

检查分享表：

```sql
USE collab_doc;
SHOW TABLES LIKE 'share_links';
```

## 配置说明

后端配置文件：

```text
backend/src/main/resources/application.yml
```

为避免把真实密码上传到 GitHub，配置中使用了环境变量占位：

```yaml
spring.datasource.password: ${MYSQL_PASSWORD:change-me}
app.jwt-secret: ${JWT_SECRET:change-this-jwt-secret-before-running-in-production}
```

本地运行前请设置环境变量，或把 `change-me` 改成你的本地 MySQL 密码。公开仓库不要提交真实密码。

## 使用 VS Code 终端启动

### 1. 启动 Spring Boot 后端

```powershell
cd C:\path\to\bishe\backend
mvn spring-boot:run
```

后端默认地址：

```text
http://127.0.0.1:8080
```

### 2. 启动 ShareDB 协同服务

```powershell
cd C:\path\to\bishe\collab-server
npm install
npm start
```

协同服务默认地址：

```text
http://127.0.0.1:3001
```

健康检查：

```text
http://127.0.0.1:3001/api/health
```

### 3. 启动前端

```powershell
cd C:\path\to\bishe\frontend
npm install
npm run dev
```

前端默认地址：

```text
http://127.0.0.1:5173
```

## 演示账号

`sql/init.sql` 中默认包含演示账号，密码为 `123456`：

| 用户名 | 角色 | 说明 |
|---|---|---|
| admin | ADMIN | 系统管理员 |
| alice | USER | 普通用户 |
| bob | USER | 协作用户 |

## 核心功能

1. 用户登录、注册、JWT 鉴权
2. 文档创建、重命名、删除、导入导出
3. 基于 Quill + ShareDB + OT 的多人实时协同编辑
4. 在线用户与远程光标显示
5. 评论批注、回复、定位原文和解决评论
6. 版本保存、版本历史查看和回滚
7. 所有者、编辑者、查看者权限控制
8. 公开、私有、指定人员访问
9. 链接分享和密码保护只读访问
10. 后台用户、统计和日志查看

## 核心代码位置

```text
frontend/src/views/Editor.vue                 编辑器主页面
frontend/src/collab/Synchronizer.js           Quill 与 ShareDB 同步
frontend/src/collab/Composition.js            中文输入法和 Delta 合并
frontend/src/collab/CollaborativeEditor.js    协同编辑封装
collab-server/src/server.js                   ShareDB 协同服务
backend/src/main/java/com/bishe/collabdoc/service/PermissionService.java  权限核心
backend/src/main/java/com/bishe/collabdoc/controller/AuthController.java   登录注册
backend/src/main/java/com/bishe/collabdoc/controller/ShareController.java  分享链接
```

## GitHub 上传说明

本仓库已通过 `.gitignore` 排除以下内容：

- `node_modules/`
- `backend/target/`
- `frontend/dist/`
- 日志文件 `*.log`
- 备份目录 `backup-*`
- 临时补丁和安装脚本

上传前建议再次执行：

```powershell
git status
```

确认没有 `node_modules`、`target`、`dist`、日志和备份文件被加入提交。

# ITGig 智接 · IT 众包接单交易平台

> 个人项目：把一份「点了就报错、钱和状态都不对」的粗糙原型，重做成**业务闭环端到端跑通、前后端契约严格一致、可独立运行**的众包交易平台。

**平台一句话**：企业发需求 → 平台审核 → 开发者投标 → 雇主选标 → 资金托管 → 交付/验收 → 自动分账结算 → 双向互评 → 提现，全程以「资源点」计价并由后端状态机与账本兜底。

---

## ⚠️ 合规声明（务必先读）

本项目为**个人项目**，定位是**沙箱演示**：

- **不提供任何真实支付通道接入**（无微信/支付宝/银行对接，无商户号、无密钥）；
- 资源点**充值到账由沙箱确认或管理员审核产生**，不是真实资金入账；
- 预付型虚拟币 + 可反向兑换在真实运营中涉及**预付资金监管与「二清」风险**；
- 界面与本文档均显式声明上述边界，**禁止**将本项目伪装成真实收款系统或用于商业运营。

---

## 1. 项目速览

| 项 | 内容 |
| --- | --- |
| 后端 | Spring Boot 3.3.5 / Java 17（实测 Java 21 可运行）/ Spring Security + JWT / Spring Data JPA |
| 数据库 | 默认 H2 文件库（MySQL 兼容模式）+ 幂等种子数据；可通过 `mysql` profile 切 MySQL 8 |
| 前端 | Vue 3 + Vite 5 + TypeScript + Element Plus + Pinia + ECharts（用户端 / 管理端双端 SPA） |
| 规模（实测） | 后端 110 个 Java 文件 / 8,667 行 / 17 张表 / 19 个枚举 / 11 个控制器；前端 48 个 `.vue`（30 页面 + 2 布局 + 15 组件） |
| 测试 | JUnit 5 + `@SpringBootTest` 全量上下文 + MockMvc，**10 个测试类 / 61 个用例，全绿**（`Tests run: 61, Failures: 0, Errors: 0, Skipped: 0`） |
| 接口文档 | Swagger UI：`http://localhost:8080/api/swagger-ui.html` |
| 端口 | 后端 `8080`（`context-path=/api`）、前端 `5173`（Vite 代理 `/api` → 8080） |

核心工程价值：**资金托管守恒**（`refund + release + fee == escrow`，破坏即 5003 回滚）、**状态机 49 组流转穷举**、**越权与实名门槛**（401/403 统一错误体）、**汇率快照不可漂移**（订单落库时固化 `exchangeRate`）。

---

## 2. 目录结构

```
itgig-platform/
├── backend/          # Spring Boot 3 后端（com.itgig.*）
├── frontend/         # Vue 3 + Vite 前端（用户端 + 管理端）
├── docs/             # SPEC.md（权威契约）+ 01~07 配套文档
├── scripts/          # 一键构建 / 启动脚本（PowerShell）
└── README.md         # 本文件
```

---

## 3. 环境要求

| 依赖 | 版本 | 说明 |
| --- | --- | --- |
| JDK | 17+ | `java -version` 确认 |
| Maven | 3.8+ | 仓库同级目录已随附 `apache-maven-3.9.12`，脚本会优先使用它；也可用 PATH 上的 `mvn` |
| Node.js | 18+（推荐 20 LTS） | 含 `npm` |
| 数据库 | 无需安装 | 默认 H2 文件库自动建表灌种子；切 MySQL 见第 5 节 |

---

## 4. 快速开始（推荐：脚本一键）

在 `itgig-platform` 目录下打开 **PowerShell**：

```powershell
# ① 全量构建：后端 clean package（含 61 例测试）+ 前端 vue-tsc + vite build
.\scripts\build-all.ps1

# ② 启动后端（默认 H2 文件库，首次自动构建；cwd 自动切到 backend）
.\scripts\start-backend.ps1

# ③ 新开一个终端启动前端
.\scripts\start-frontend.ps1
```

然后浏览器打开 <http://localhost:5173>（后端 API <http://localhost:8080/api>）。

常用开关：

```powershell
.\scripts\start-backend.ps1 -Rebuild          # 强制重新打包后启动
.\scripts\start-backend.ps1 -Reset            # 清空 backend\data 与 uploads，回到纯净种子态
.\scripts\start-frontend.ps1 -Install         # 强制重装 node_modules
.\scripts\build-all.ps1 -SkipFrontend         # 只构建后端
```

### 手动命令（等价）

```powershell
# 后端：注意必须 -f 指定 pom，且启动时 cwd = backend
mvn -B -f backend\pom.xml -DskipTests package
cd backend
java -jar target\itgig-backend.jar

# 前端
cd frontend
npm install
npm run dev
```

> **Windows 中文路径两条硬约束**（踩过的坑，务必遵守）：
> 1. **禁用 `mvn spring-boot:run`** —— Maven argfile 以 GBK 写入，`@target\...argLine` 回读时中文路径乱码导致 fork 失败；一律 `java -jar`。
> 2. **启动后端的 `cwd` 必须是 `backend`** —— H2 文件库与上传目录是相对路径 `./data/itgig`、`./uploads`，cwd 不对会落在别处以「看起来数据丢了」。
> 另：PowerShell 下给 Maven 追加 `-D` 参数容易被解析成 lifecycle phase，`build-all.ps1` 已用数组传参规避。

---

## 5. 切换 MySQL 8

```powershell
# 1) 建库
#    CREATE DATABASE itgig DEFAULT CHARACTER SET utf8mb4;
# 2) 修改 backend/src/main/resources/application-mysql.yml 的用户名/密码
# 3) 启动
.\scripts\start-backend.ps1 -Profile mysql
```

MySQL 下 `ddl-auto` 同样为 `update`，首次启动自动建 17 张表并灌入种子数据。

---

## 6. 种子账号清单

统一密码：**`123456`**（种子数据由 `DataSeeder` 幂等生成，重复启动不会重复插入）。

| 账号 | 角色 | 实名 | 等级 | 用途 |
| --- | --- | --- | --- | --- |
| `admin` | ADMIN | — | — | 管理后台：需求审核、实名审核、充值审核、提现审核、纠纷仲裁、平台参数 |
| `platform` | ADMIN | — | — | 平台抽成收益账户（`WalletService` 按用户名锁定，勿登录操作） |
| `client01` | CLIENT | 已实名 | — | 主演示雇主：500,000 资源点（经 PAID 充值订单入账）、有多条在跑项目 |
| `client02` ~ `client05` | CLIENT | 已实名 | — | 其他雇主（含 PENDING / REJECTED 充值订单各一笔，用于演示审核三态） |
| `dev01` | DEVELOPER | **未实名** | Lv1 | **专门用于演示投标被拦 2003 / 提现被拦 2003** |
| `dev02` ~ `dev04` | DEVELOPER | 已实名 | Lv2~Lv4 | 覆盖投标链路与等级折扣起步档（Lv3–Lv4：抽成率折扣 10%、提现手续费 0.9%） |
| `dev05` | DEVELOPER | 已实名 | Lv4 | 种子预充值 10,000 资源点，可演示小额场景 |
| `dev06` / `dev07` | DEVELOPER | 已实名 | Lv5 | Lv5 权益：抽成率折扣 20%（界面显示「抽成8折」）+ 提现免手续费；**dev06 是提现演示账号**：种子预充值 20,000 点，其中 8,000 点已被种子自带的 PENDING 提现单冻结，可提现余额 12,000 点（正好用来演示 `admin` 后台「提现审核」打款） |
| `dev08` | DEVELOPER | 已实名 | Lv6 | 最高等级：抽成率折扣 30% + 提现免手续费 + 首页优先推荐位（`sort=recommended`） |

> 同一账号可同时持有 `CLIENT` + `DEVELOPER` 双角色（SPEC §2），角色只决定接口可用性，判定一律在后端。

---

## 7. 闭环演示脚本（10 步，按序走一遍即全链路）

1. 用 `client02` 登录 → 「发布需求」→ 提交后状态 `PENDING_REVIEW`。
2. 换 `admin` → 后台「需求审核」→ 通过 → 需求转 `OPEN`，出现在大厅。
3. 换 `dev02` → 需求详情投标；**先切 `dev01` 试一次投标 → 403 / `2003` 未实名**，这是预期拦截。
4. `dev02` 投标成功 → `client02` 在「我的需求」查看投标列表 → 选标 → 项目 `ACTIVE`，**预算从雇主钱包冻结进托管**（钱包页可见 `frozenAmount` 增加、账本多一条 ESCROW）。
5. `dev02` → 项目详情提交进度 → 上传「交付物」（含说明与附件）。
6. `client02` → 「要求修改」退回 → `dev02` 二次交付 → 状态回到 `DELIVERED`。
7. `client02` → 「验收通过」→ 结算自动发生：`platformFee = price × feeRate`（HALF_UP 2 位），**四条流水**（解冻/收入/手续费/支出）一次写入，断言 `refund + release + fee == escrow`。
8. 双向互评：`client02` 评 `dev02`（+成长值）→ `dev02` 成长值/等级更新；**重复评价 → 5005**（一人一次约束）。
9. `dev06`（Lv5、已实名、可提现 12,000 点）→ 钱包「申请提现」：输 `10` 或 `999` 点 → `5004` 低于下限；输 `100000` 点 → `5002` 可提现余额不足；输 `5000` 点 → 申请成功并冻结。被拦下的三笔**不会改动钱包**（`balance`/`frozenAmount` 保持不变，事务回滚生效）。守卫顺序固定为 `5004` → `2003` → `5002`，所以「未实名 `2003`」这一档要切到 `dev01` 演示（`dev06` 已实名不会触发）。
10. `admin` → 后台「提现审核」打款 → 钱包扣减冻结与总支出；「充值订单审核」通过一笔 PENDING → 点数到账；「平台参数」把 `escrow.auto.accept.days` 改小即时生效（`EscrowAutoAcceptJob` 定时自动验收）。

每一步的界面表现、按钮显隐依据均来自后端 `ProjectView.actions.*`（前端只做显隐，不做状态判定）。更完整的 15 步现场答辩脚本见 [docs/07-答辩要点与亮点陈述.md](docs/07-答辩要点与亮点陈述.md) §6。

---

## 8. 测试与验收

```powershell
mvn -B -f backend\pom.xml test
```

预期：`Tests run: 61, Failures: 0, Errors: 0, Skipped: 0`（10 个测试类）。逐类结果、61 条用例的 `@DisplayName` 原文、测试基座隔离纪律与已知缺口见 [docs/05-测试报告.md](docs/05-测试报告.md)。

> 关于并发：**本项目未使用 `@Version` 乐观锁或 `@Lock(PESSIMISTIC)` 悲观锁**（全主源码检索零命中），资金安全依赖「单写入口 + 事务边界 + 不变量断言」三条纪律，在单实例演示场景下成立；多实例部署仍需补行级锁。该边界在 SPEC §9 与 docs/05 §6 中如实记录，答辩时按此口径表述。

---

## 9. 文档索引

| 文档 | 内容 |
| --- | --- |
| [docs/SPEC.md](docs/SPEC.md) | **唯一权威契约**：领域模型、状态机、资金算法、AMENDMENT v2.1/v2.2 |
| [docs/01-系统架构与技术选型.md](docs/01-系统架构与技术选型.md) | 分层架构、模块划分、选型理由 |
| [docs/02-数据库设计.md](docs/02-数据库设计.md) | 17 张表字段、索引、关系与 ER 说明 |
| [docs/03-接口文档.md](docs/03-接口文档.md) | 全量接口契约、错误码表、请求/响应样例 |
| [docs/04-核心算法与状态机.md](docs/04-核心算法与状态机.md) | 托管守恒、状态机矩阵、成长值/等级/费率、提现守卫 |
| [docs/05-测试报告.md](docs/05-测试报告.md) | 61 例逐条结果、资金一致性专项论证、已知缺口 |
| [docs/06-部署运行手册.md](docs/06-部署运行手册.md) | 环境、构建、启动、MySQL 切换、故障排查 |
| [docs/07-答辩要点与亮点陈述.md](docs/07-答辩要点与亮点陈述.md) | 开场陈述、五大亮点、高频问答、演示脚本、红线对照 |

---

## 10. 已知不足（主动披露）

- 无数据库行级/乐观锁，未做多用户并发压测；
- 前端只有 `vue-tsc` 类型检查，**没有组件级自动化测试**，交互靠人工验收 + 后端契约保证；
- 支付通道为沙箱模拟，无回调签名验签的真实实现；
- 实体未声明二级索引（`@Index` 零命中），大表查询依赖默认主键；
- 提现费率与等级费率折扣两套口径并存，已在 docs/04 §10 登记差异。

完整清单见 docs/05 §7 与 docs/07 §7。

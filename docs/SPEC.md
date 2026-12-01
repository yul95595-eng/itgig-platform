# ITGig 智接 · IT众包接单交易平台 —— 权威设计规范 v2.0

> 本文件是**唯一事实来源（Single Source of Truth）**。后端、前端、文档一律以此为准。
> 任何字段名、枚举值、路径、状态流转都必须逐字对齐，禁止各自发明。
> 本项目为重构版，完全替代旧目录 `ITd/`（旧项目仅作意图参考，不迁移代码与数据）。

---

## 0. 为什么要重构（旧项目致命缺陷清单，必须避免重演）

| # | 旧项目问题 | 本项目对策 |
|---|---|---|
| 1 | 无投标/报价表，"接单"= 开发者单方面 `POST /projects`，客户无选择权 | 引入 `proposals` 实体 + 选标成交接口 |
| 2 | 无评价表，评分只是散落在 users 上的死字段 | 引入双向 `reviews`（一项目每方向仅一条） |
| 3 | 无资金托管：钱包 add/deduct 完全脱钩，支付页全 mock | 引入托管冻结/放款/退款 + 不可变账本 `wallet_transactions` |
| 4 | 状态是裸字符串，无状态机；后端无条件覆盖前端传的状态 | 枚举 + 集中式合法流转校验，非法流转抛业务异常 |
| 5 | JWT 生成了但**没人验**，`SecurityConfig` 全部 `permitAll`，无 `OncePerRequestFilter` | 真实 JWT 过滤器链 + 方法级授权 |
| 6 | 全面越权（任意 userId 可读写他人钱包/消息/资料），密码哈希随 `GET /users` 泄露 | 服务端从 SecurityContext 取当前用户 + 所有权校验 + DTO 脱敏 |
| 7 | 前后端契约错配：前端发 JSON body，后端 `@RequestParam` → 充值提现恒 400 | 本文件锁定每个接口的入参形态 |
| 8 | 前端字段名错误（`createTime` vs `createdAt`、`completedProjects` vs `completedCount`） | 本文件锁定每个响应的字段名 |
| 9 | 9 个独立 HTML 页面全是写死假数据，无加载入口；SPA 与多页混用互不兼容 | 单一 Vue SPA，无 mock 数据 |
| 10 | `application.yml` 用 H2 内存 + `create-drop`，`init.sql`（MySQL语法）永不执行，且无种子数据 → 演示时全空表 | H2 文件库 + 幂等种子数据（`DataSeeder`） |
| 11 | `@Transactional` 全项目 0 次，注册要写 3 张表 | 服务层事务边界 + 全局异常处理器 |
| 12 | 无全局异常处理，各 Controller 把 `e.getMessage()` 原样吐给前端 | `@RestControllerAdvice` + 统一错误码 |

---

## 1. 技术栈与工程结构

### 1.1 技术选型
- **后端**：Java 21、Spring Boot 3.3.x、Spring Security 6.3、Spring Data JPA、Hibernate 6、H2 2.2（默认，文件模式）、MySQL 8（profile 可切换）、jjwt 0.12.x、Lombok、springdoc-openapi 2.x（Swagger UI）、Validation。
- **前端**：Vue 3.4 + TypeScript 5 + Vite 5、Vue Router 4、Pinia 3、Element Plus 2.x、ECharts 5（数据看板）、Axios、Day.js。
- **构建**：Maven（用仓库内 `../apache-maven-3.9.12/bin/mvn.cmd`，已验证可用）+ npm（registry 已验证可用）。

### 1.2 目录结构
```
itgig-platform/
├── backend/
│   ├── pom.xml
│   └── src/main/java/com/itgig/
│       ├── ItGigApplication.java
│       ├── common/          # ApiResponse, 错误码, 业务异常, 全局异常处理, 分页包装
│       ├── config/          # SecurityConfig, JwtAuthFilter, OpenApiConfig, WebConfig(CORS), JacksonConfig
│       ├── domain/enums/    # 所有状态与分类枚举
│       ├── domain/entity/   # JPA 实体
│       ├── repository/      # Spring Data JPA
│       ├── service/         # 业务服务（含状态机、结算、账本）
│       ├── web/             # REST 控制器（薄，只做绑定与授权声明）
│       ├── dto/             # 请求/响应 DTO（严禁实体直接暴露）
│       ├── security/        # CurrentUser 解析、SecurityPrincipal
│       └── init/            # DataSeeder 幂等种子数据
│   └── src/main/resources/
│       ├── application.yml            # 默认 H2 文件库
│       ├── application-mysql.yml      # MySQL 8
│       └── static/                    # 前端构建产物落此（可选一体化部署）
│   └── src/test/java/...              # 状态机 + 结算算法 + 越权 单元测试
├── frontend/                # Vue3 SPA
├── docs/                    # SPEC.md + 架构/数据库/接口/测试/答辩文档
└── scripts/                 # start-backend.ps1 / start-frontend.ps1 / build-all.ps1
```

### 1.3 端口与代理
- 后端 `http://localhost:8080/api`（context-path 为空，所有接口以 `/api` 开头）。
- 前端开发 `http://localhost:5173`，Vite `server.proxy` 把 `/api` → `http://localhost:8080`，因此前端代码内**不得**硬编码 `localhost:8080`，统一 `const API_BASE = '/api'`。
- H2 控制台：`/api/h2-console`（仅 dev profile 开启）。
- Swagger：`/api/swagger-ui.html`。

---

## 2. 角色与账号模型

- 角色集合 `roles`：`CLIENT`（需求方）、`DEVELOPER`（接单方）、`ADMIN`（管理员）。
- **一个账号可同时拥有 CLIENT 与 DEVELOPER**（修正旧项目单角色的不合理设计）。前端提供"身份切换"，切换只影响界面，权限由后端按 `roles` 判定。
- 接单能力受**实名认证**门槛限制：`realnameStatus = VERIFIED` 才能投标（旧项目等级/认证全为 UI 文案，此处真实落地）。
- `accountStatus`：`ACTIVE` / `FROZEN` / `BANNED`（管理员可置）。非 ACTIVE 一律拒绝登录与写操作。

---

## 3. 领域枚举（**逐字对齐，前端下拉/标签直接引用这些字符串**）

```java
Role            : CLIENT, DEVELOPER, ADMIN
AccountStatus   : ACTIVE, FROZEN, BANNED
RealnameStatus  : UNVERIFIED, PENDING, VERIFIED, REJECTED
RequirementStatus: PENDING_REVIEW, OPEN, ASSIGNED, COMPLETED, CANCELLED, REJECTED
                  // 发布后先 PENDING_REVIEW（平台审核开关可关闭→直接 OPEN）
RequirementCategory: WEB, APP, UI, API, DATA, AI, OPS, OTHER
                  // 中文标签：网站开发/移动应用/UI设计/接口与后端/数据分析/人工智能/运维部署/其他
ProposalStatus  : SUBMITTED, ACCEPTED, REJECTED, WITHDRAWN
ProjectStatus   : PENDING_FUNDING, IN_PROGRESS, DELIVERED, REVISION, COMPLETED, CANCELLED, DISPUTED
                  // 中文：待托管付款/进行中/已交付待验收/需修改/已完成/已取消/纠纷中
DeliverableStatus: PENDING_ACCEPT, ACCEPTED, REJECTED_REVISION
ReviewDirection : CLIENT_TO_DEVELOPER, DEVELOPER_TO_CLIENT
TransactionType : RECHARGE, WITHDRAW, WITHDRAW_HOLD, WITHDRAW_REJECT_RETURN,
                  ESCROW_FREEZE, ESCROW_RELEASE, PLATFORM_FEE, SETTLE_INCOME, REFUND, ADJUST
TransactionStatus: PENDING, SUCCESS, FAILED
WithdrawStatus  : PENDING, APPROVED, REJECTED
WithdrawMethod  : ALIPAY, WECHAT, BANK
RechargeOrderStatus: PENDING(待支付), PAID(已到账), REJECTED(已驳回), CLOSED(已关闭)
                  // AMENDMENT v2.1 新增，见 §11.3
DisputeStatus   : OPEN, RESOLVED, WITHDRAWN
DisputeResolution: REFUND_FULL, REFUND_PARTIAL, RELEASE_FULL, RELEASE_PARTIAL
NotificationType: SYSTEM, REQUIREMENT, PROPOSAL, PROJECT, PAYMENT, MESSAGE, REVIEW, ADMIN
Message         : conversationType = REQUIREMENT, PROJECT
```

---

## 4. 数据库设计（**17 张表**，其中第 17 张 `recharge_orders` 由 §11.3（AMENDMENT v2.1）追加；原 v2.0 标题误记「16 张」，已按实体实测订正）

约定：表名蛇形复数；主键 `id BIGINT auto`；时间 `created_at` / `updated_at` 由 JPA Auditing 维护；**金额一律 `DECIMAL(12,2)`（Java 侧 `BigDecimal`，禁止 double）**；JSON 序列化为字符串数字。
所有外键关系在 JPA 侧用 `@ManyToOne(LAZY)` + 冗余 `xxx_id` 只读字段用于 DTO 映射。

### 4.1 `users`
`id, username(UQ,50), email(UQ,100), password_hash(100), nickname(50), avatar_url(255), phone(20), bio(500), city(50), skills(500, 逗号分隔), years_of_experience INT, account_status, realname_status, real_name(50), id_card_no_masked(30), client_rating_avg DECIMAL(3,2) DEFAULT 0, client_rating_count INT DEFAULT 0, dev_rating_avg DECIMAL(3,2) DEFAULT 0, dev_rating_count INT DEFAULT 0, completed_projects INT DEFAULT 0, total_earned DECIMAL(14,2) DEFAULT 0, last_checkin_date DATE, created_at, updated_at`

### 4.2 `user_roles`
`user_id, role` ；联合唯一 `(user_id, role)`。

### 4.3 `requirements`（需求/招标）
`id, client_id, title(100), description TEXT, category, skill_tags(255), budget_min DECIMAL(12,2), budget_max DECIMAL(12,2), expected_days INT, deadline DATE, status, view_count INT DEFAULT 0, bid_count INT DEFAULT 0, accepted_proposal_id, reject_reason(255), published_at, closed_at, created_at, updated_at`

### 4.4 `proposals`（投标报价）— **旧项目完全缺失的核心实体**
`id, requirement_id, developer_id, price DECIMAL(12,2), delivery_days INT, cover_letter TEXT, portfolio_url(255), status, decided_at, created_at, updated_at`
唯一约束 `(requirement_id, developer_id)`：一人一标，可反复编辑直至 `SUBMITTED`。

### 4.5 `projects`（成交订单）
`id, project_no(32,UQ), requirement_id(UQ), proposal_id(UQ), client_id, developer_id, title(100), agreed_price DECIMAL(12,2), fee_rate DECIMAL(5,4)（成交时快照）, platform_fee DECIMAL(12,2), escrow_amount DECIMAL(12,2), developer_income DECIMAL(12,2), status, progress INT DEFAULT 0, deliverable_round INT DEFAULT 0, milestone_note(500), funded_at, started_at, delivered_at, completed_at, cancelled_at, close_reason(255), created_at, updated_at`

### 4.6 `project_deliverables`（交付物）
`id, project_id, round INT, note TEXT, file_urls TEXT(逗号分隔), submitted_by, status, review_note(500), reviewed_at, created_at`

### 4.7 `reviews`（双向互评）— **旧项目缺失**
`id, project_id, from_user_id, to_user_id, direction, score INT(1..5), tags(255), comment TEXT, quality_score INT, speed_score INT, service_score INT, created_at`
唯一约束 `(project_id, direction)`。

### 4.8 `wallets`
`id, user_id(UQ), balance DECIMAL(12,2) DEFAULT 0, frozen_amount DECIMAL(12,2) DEFAULT 0, total_income DECIMAL(14,2) DEFAULT 0, total_expense DECIMAL(14,2) DEFAULT 0, updated_at`
> `balance`/`frozen_amount` 永不为负；所有变更必须走 `WalletService` 并写账本。

### 4.9 `wallet_transactions`（不可变账本）
`id, txn_no(40,UQ), user_id, wallet_id, type, status, direction(IN/OUT), amount DECIMAL(12,2), balance_after DECIMAL(12,2), frozen_after DECIMAL(12,2), project_id, ref_type(30), ref_id, remark(255), created_at`
> 只允许 INSERT，禁止 UPDATE/DELETE（对账与审计依据）。

### 4.10 `withdrawal_requests`（提现审核）
`id, user_id, amount, method, account_info(255), real_name(50), status, admin_id, admin_remark(255), txn_no(40), processed_at, created_at`

### 4.11 `disputes`（纠纷与仲裁）
`id, project_id, initiator_id, respondent_id, reason(100), detail TEXT, claim_amount DECIMAL(12,2), status, resolution, refund_amount DECIMAL(12,2), release_amount DECIMAL(12,2), fee_amount DECIMAL(12,2), admin_id, admin_note(500), resolved_at, created_at`

### 4.12 `conversations` / `chat_messages`
`conversations`: `id, conversation_type, ref_id, user_a_id, user_b_id, last_message_id, last_message_at, created_at`；唯一 `(conversation_type, ref_id, user_a_id, user_b_id)`。
`chat_messages`: `id, conversation_id, sender_id, content TEXT, file_urls(500), is_read BOOL DEFAULT 0, created_at`。

### 4.13 `notifications`
`id, user_id, type, title(100), content(500), link(255), read_flag BOOL DEFAULT 0, created_at`。

### 4.14 `user_growth`（经验等级，独立于 users 以便扩展）
`id, user_id(UQ), growth_value INT DEFAULT 0, level INT DEFAULT 1, completed_count INT DEFAULT 0, five_star_count INT DEFAULT 0, updated_at`

### 4.15 `platform_settings`
`config_key(60,UQ), config_value(255), description(255), updated_at`
种子（以 `DataSeeder.seedAll()` 为准）：`platform.fee.rate=0.10`、`platform.requirement.autoReview=false`、
`withdraw.min.amount=1000`、`withdraw.fee.rate=0.01`、`escrow.auto.accept.days=7`，另加 §11.2 的资源点五键。
说明：`autoReview` 种子值取 `false` 而非 v2.0 草案的 `true` —— 目的是让演示库留下 `PENDING` 状态的需求，
使后台「需求审核」有真实可操作对象（否则审核页恒为空）；用户在界面上发布的需求仍会因该键为 `false` 进入待审队列，
管理员审核通过后才 `OPEN`，这条链路本身即 §6.10 的验收项之一。`withdraw.min.amount` 单位为资源点（§11.2 覆盖 v2.0 的 100 元）。

---

## 5. 核心业务规则（算法必须逐条实现，并配单元测试）

### 5.1 交易全流程状态机

```
Requirement:  PENDING_REVIEW --approve--> OPEN
              PENDING_REVIEW --reject--> REJECTED
              OPEN --选标成交(acceptProposal)--> ASSIGNED
              OPEN --客户撤回--> CANCELLED
              ASSIGNED --项目 COMPLETED--> COMPLETED
              ASSIGNED --项目 CANCELLED（未付款取消/全额退款）--> OPEN? 否 → CANCELLED
Project（关键交付物）:
  acceptProposal 成功 → 创建 Project(status=PENDING_FUNDING)
  PENDING_FUNDING --客户托管付款--> IN_PROGRESS
  PENDING_FUNDING --超时/任一方取消--> CANCELLED（无资金动作，仅关标）
  IN_PROGRESS --开发者提交交付物--> DELIVERED
  DELIVERED --客户要求修改--> REVISION
  REVISION  --开发者重新提交--> DELIVERED
  DELIVERED --客户验收通过--> COMPLETED（触发放款结算 + 通知双方互评）
  IN_PROGRESS/DELIVERED/REVISION --任一方发起纠纷--> DISPUTED
  DISPUTED --管理员仲裁--> COMPLETED 或 CANCELLED（按 resolution 分账）
  IN_PROGRESS/REVISION --双方协商取消--> CANCELLED（全额退款给客户）
```
非法流转 → `BusinessException(ErrorCode.INVALID_STATE_TRANSITION)` → HTTP `409`。
状态集合定义集中在 `ProjectStatus.canTransitTo(...)` / `RequirementStatus.canTransitTo(...)`，Service 只调用、不重复写 if。

### 5.2 资金托管与平台抽成（escrow + settlement）

**成交时**（`acceptProposal`，锁定价格快照）：
- `escrowAmount = proposal.price`
- `feeRate = 平台抽成率 × (1 - 等级折扣)`，等级折扣见 5.4；结果保留 4 位小数。
- `platformFee = round(escrowAmount × feeRate, HALF_UP, 2)`
- `developerIncome = escrowAmount − platformFee`

**客户托管付款**（`POST /projects/{id}/escrow`，前置：状态 `PENDING_FUNDING` 且为本人项目）：
- 校验 `wallet.balance ≥ escrowAmount`，否则 `INSUFFICIENT_BALANCE` → `400`。
- `balance −= escrow`；`frozen += escrow`。
- 账本：`ESCROW_FREEZE / OUT`，一条。
- 项目 → `IN_PROGRESS`，`funded_at/started_at = now`。

**验收放款**（`POST /projects/{id}/accept`，前置：`DELIVERED` 且为客户本人）：
- 客户 `frozen −= escrow`（不动 balance）。
- 开发者 `balance += developerIncome`，`total_income += developerIncome`；账本 `SETTLE_INCOME / IN`。
- 平台收入账本 `PLATFORM_FEE / OUT`（记在客户维度或平台虚拟账号 `PLATFORM`，二选一但需一致；本项目记 `user_id=平台系统账号`，种子预建 username=`platform` 的系统用户）。
- 项目 → `COMPLETED`；需求 → `COMPLETED`；开发者 `completed_projects+1`。
- 触发成长值（5.3）与双向待评价通知。

**取消退款**（`POST /projects/{id}/cancel`）：
- 若已托管：客户 `frozen −= escrow`、`balance += escrow`，账本 `REFUND / IN`；`platformFee=0`。
- 若未托管：无资金动作。
- 项目 → `CANCELLED`，需求 → `CANCELLED`，同需求其他 `SUBMITTED` 标保持（不复活投标，仅归档）。

**仲裁分账**（`PUT /admin/disputes/{id}/resolve`）：
- `REFUND_FULL`：全额退客户，`platformFee=0`，项目 `CANCELLED`。
- `REFUND_PARTIAL(refundAmount,releaseAmount)`：`refundAmount` 退客户、`releaseAmount` 付开发者、剩余 `escrow − refund − release` 作平台手续费；要求 `refund+release ≤ escrow`。
- `RELEASE_FULL`：全额付开发者，平台费按快照另计并从托管扣除。
- `RELEASE_PARTIAL`：同 PARTIAL 逻辑但比例不同。
- 每次仲裁必须产生对应账本记录并保证 **托管金额守恒**：`refundAmount + releaseAmount + feeAmount == escrowAmount`（断言校验，违反则 `500 ESCROW_IMBALANCE`）。

上述「验收放款」有**两个入口**：客户手动 `POST /projects/{id}/accept`，以及交付后超过 `escrow.auto.accept.days` 天
未验收时的**定时自动验收**（执行器与算法口径见 §12，两者复用同一段结算实现，资金结果完全等价）。

**账本守恒不变量**（每次写账本后断言）：`balance ≥ 0 ∧ frozen ≥ 0 ∧ 同一项目托管冻结与释放净额最终为 0`。

### 5.3 经验成长值（落地旧项目仅存在于 UI 文案的规则）
| 事件 | 成长值 |
|---|---|
| 完成项目 | `50 + min(450, floor(price/100) * 5)`（100 元档 +5，上限 500） |
| 收到 5 星评价 | +50 |
| 收到 4 星评价 | +20 |
| 资料完整度首次 ≥ 80% | +100 |
| 实名认证通过 | +200 |
| 每日签到 | +5（`last_checkin_date` 幂等，一天仅一次） |

等级阈值沿用旧项目已验证的设计（`ExperienceService`）：
`Lv1 0–499 新手开发者 / Lv2 500–999 初级 / Lv3 1000–1999 中级 / Lv4 2000–4999 高级 / Lv5 5000–9999 资深 / Lv6 ≥10000 专家`。

### 5.4 等级权益（旧项目为纯文案 → 真实生效）
- `Lv1–Lv2`：抽成率无折扣；提现手续费 1%。
- `Lv3–Lv4`：抽成率折扣 10%；提现手续费 0.9%。
- `Lv5`：抽成率折扣 20%；提现免手续费。
- `Lv6`：抽成率折扣 30%；提现免手续费 + 首页优先推荐位（`sort=recommended`）。

### 5.5 投标与选标规则
- 仅 `OPEN` 需求可投标；需求方本人不可投自己的标。
- 未实名认证（非 `VERIFIED`）不可投标 → `403 REALNAME_REQUIRED`。
- 同一需求同一开发者仅一条投标（可覆盖更新，状态须为 `SUBMITTED`）。
- 客户选定某标 → 该标 `ACCEPTED`，同需求其余 `SUBMITTED` 标自动 `REJECTED`，需求 → `ASSIGNED`。
- 客户可 `REJECT` 单个投标，不影响需求状态。
- 开发者可在需求未成交前 `WITHDRAW` 自己的 `SUBMITTED` 标。

### 5.6 提现流程（必须经审核，修正旧项目"凭空扣钱"）
1. 申请：`amount ≥ 100`、`balance ≥ amount` → `balance −= amount`、`frozen += amount`，账本 `WITHDRAW_HOLD / OUT`，建 `PENDING` 提现单。
2. 审核通过：`frozen −= amount`，账本 `SUCCESS`（真正出金），提现单 `APPROVED`。
3. 审核驳回：`frozen −= amount`、`balance += amount`，账本 `WITHDRAW_REJECT_RETURN / IN`，提现单 `REJECTED`。

### 5.7 充值（模拟支付网关，接口层显式标注为 sandbox，禁止伪装真实收款）
`POST /wallet/recharge {amount, method}` → 直接 `balance += amount`，`total_expense` 不变，账本 `RECHARGE / IN`，remark 记 `SANDBOX:<method>`。前端页面必须有"沙箱环境，不产生真实资金流转"提示。

---

## 6. API 契约（REST，全部 `/api` 前缀）

### 6.1 统一响应封装（**旧项目前端因字段名不一致全线报错，此处锁死**）
```json
{ "code": 0, "message": "ok", "data": {}, "timestamp": 1730000000000 }
```
- `code`：**0 表示成功**；非 0 为业务错误码（字符串枚举名放 `message` 前？不，数字码 + 中文 message）。分页数据 `data = { "content": [...], "page": 0, "size": 20, "totalElements": 137, "totalPages": 7 }`。
- HTTP 状态：成功 200/201；参数校验失败 400；未登录 401；权限不足 403；不存在 404；状态流转非法 409；其他 500。
- 业务错误码表（`ErrorCode`，code → 含义）：
  `1001 VALIDATION_FAILED / 1002 BAD_REQUEST / 2001 UNAUTHORIZED / 2002 FORBIDDEN / 2003 REALNAME_REQUIRED / 2004 ACCOUNT_NOT_ACTIVE / 3001 NOT_FOUND / 4001 DUPLICATE_USERNAME / 4002 DUPLICATE_EMAIL / 4003 INVALID_CREDENTIALS / 4005 ALREADY_BID / 4006 REQUIREMENT_NOT_OPEN / 4007 SELF_BID_FORBIDDEN / 4008 PROPOSAL_ALREADY_DECIDED / 5000 INTERNAL_ERROR / 5001 INVALID_STATE_TRANSITION / 5002 INSUFFICIENT_BALANCE / 5003 ESCROW_IMBALANCE / 5004 WITHDRAW_BELOW_MIN / 5005 ALREADY_REVIEWED / 5006 ALREADY_CHECKED_IN / 5007 INVALID_RECHARGE_AMOUNT / 5008 RECHARGE_SANDBOX_DISABLED / 6001 FILE_TOO_LARGE`
- **鉴权失败同样返回统一封装**（`SecurityConfig` 注入 `AuthenticationEntryPoint` / `AccessDeniedHandler`，用同一个 `ObjectMapper` 写体）：未登录/坏 token → `401 {code:2001}`；已登录但无权（含 `@PreAuthorize` 与 `hasRole('ADMIN')`）→ `403 {code:2002}`；未实名投标 → `403 {code:2003}`。禁止出现"401 空响应体"，否则前端拦截器无法区分。
- 时间字段统一 ISO-8601 字符串（`LocalDateTime` → `yyyy-MM-dd HH:mm:ss`，Jackson 全局配置），日期 → `yyyy-MM-dd`。**响应字段一律小驼峰**。

### 6.2 认证 Auth
| 方法 | 路径 | 鉴权 | 请求体 | `data` |
|---|---|---|---|---|
| POST | `/api/auth/register` | 公开 | `{username,email,password,nickname,roles:["CLIENT"],phone,skills,city}` | `{accessToken,tokenType,expiresIn,user:UserView}` |
| POST | `/api/auth/login` | 公开 | `{username,password}` | 同上 |
| POST | `/api/auth/logout` | 需登录 | — | `null` |
| GET | `/api/auth/me` | 需登录 | — | `UserView` |

`UserView`（**永不包含 password_hash**）：
`{id, username, nickname, email, avatarUrl, phone, bio, city, skills:["Vue","Java"], yearsOfExperience, roles:[...], accountStatus, realnameStatus, clientRatingAvg, clientRatingCount, devRatingAvg, devRatingCount, completedProjects, totalEarned, growthValue, level, levelName, profileCompleteness, balance, frozenAmount, createdAt}`

JWT：`Authorization: Bearer <token>`，HS256，密钥在 `application.yml`（dev 值明示），有效期 7 天。Claims：`sub=userId`、`username`、`roles`。**过滤器必须真实校验并把 `SecurityPrincipal` 放入 SecurityContext**；`/api/auth/login`、`/api/auth/register`、`/api/h2-console/**`、`/api/swagger-ui/**`、`/api/v3/api-docs/**`、`GET /api/requirements/**`（列表与详情允许游客浏览）为公开；其余一律需登录；`/api/admin/**` 需 `ADMIN`。写操作必须从 `SecurityPrincipal` 取用户，**禁止**从路径/body 接受 userId 作为身份来源。

### 6.3 需求 Requirements
| 方法 | 路径 | 鉴权 | 说明 |
|---|---|---|---|
| POST | `/api/requirements` | CLIENT | `{title,description,category,skillTags:["Vue"],budgetMin,budgetMax,expectedDays,deadline}` → `RequirementView` |
| GET | `/api/requirements` | 公开 | query: `status,category,q,skillTag,budgetMin,budgetMax,sort(latest|budgetDesc|budgetAsc|mostBid),page,size` → 分页 `RequirementView`（仅 OPEN/COMPLETED 对游客可见） |
| GET | `/api/requirements/{id}` | 公开 | `RequirementView`，`view_count+1` |
| PUT | `/api/requirements/{id}` | 作者 | 仅 `PENDING_REVIEW/OPEN` 可改 |
| POST | `/api/requirements/{id}/cancel` | 作者 | `OPEN → CANCELLED` |
| GET | `/api/requirements/mine` | CLIENT | query `status,page,size` |
| GET | `/api/requirements/{id}/proposals` | 作者 | 投标列表（客户可见开发者脱敏联系方式） |

`RequirementView`：`{id,title,description,category,categoryLabel,skillTags,budgetMin,budgetMax,expectedDays,deadline,status,statusLabel,viewCount,bidCount,acceptedProposalId,createdAt,publishedAt,client:{id,nickname,avatarUrl,clientRatingAvg,clientRatingCount,completedProjects},canBid,canManage,disputeReason?}`

### 6.4 投标 Proposals
| 方法 | 路径 | 鉴权 | 请求 |
|---|---|---|---|
| POST | `/api/requirements/{id}/proposals` | DEVELOPER(已实名) | `{price,deliveryDays,coverLetter,portfolioUrl}` |
| PUT | `/api/proposals/{id}` | 作者 | 同上（仅 `SUBMITTED`） |
| POST | `/api/proposals/{id}/accept` | 需求作者 | 无 body → `{project:ProjectView}` |
| POST | `/api/proposals/{id}/reject` | 需求作者 | `{reason?}` |
| POST | `/api/proposals/{id}/withdraw` | 投标作者 | 无 body |
| GET | `/api/proposals/mine` | DEVELOPER | query `status,page,size` |
| GET | `/api/proposals/{id}` | 相关方 | `ProposalView` |

`ProposalView`：`{id,requirementId,requirementTitle,price,deliveryDays,coverLetter,portfolioUrl,status,statusLabel,decidedAt,createdAt,developer:{id,nickname,avatarUrl,devRatingAvg,devRatingCount,completedProjects,level,levelName,skills,bio}}`

### 6.5 项目 Projects（订单）
| 方法 | 路径 | 鉴权 | 请求 / 说明 |
|---|---|---|---|
| GET | `/api/projects/mine` | 登录 | query `role(client|developer),status,page,size` |
| GET | `/api/projects/{id}` | 双方 | `ProjectView`（含 timeline 与 deliverables） |
| POST | `/api/projects/{id}/escrow` | 客户 | `{}` → 托管付款，`IN_PROGRESS` |
| PUT | `/api/projects/{id}/progress` | 开发者 | `{progress,note}`（仅 `IN_PROGRESS/REVISION`） |
| POST | `/api/projects/{id}/deliverables` | 开发者 | `{note,fileUrls:["..."]}` → `DELIVERED`，`round+1` |
| POST | `/api/projects/{id}/accept` | 客户 | 验收 → 结算放款 → `COMPLETED` |
| POST | `/api/projects/{id}/request-revision` | 客户 | `{note}` → `REVISION` |
| POST | `/api/projects/{id}/cancel` | 双方 | `{reason}` → `CANCELLED`（含退款） |
| POST | `/api/projects/{id}/disputes` | 双方 | `{reason,detail,claimAmount}` |
| GET | `/api/projects/dashboard` | 登录 | `{requirementCount,openCount,bidCount,activeProjects,completedProjects,totalEarned,totalSpent,balance,frozenAmount,avgRating,unreadMessages,unreadNotifications}` |

`ProjectView`：`{id,projectNo,requirementId,proposalId,title,client:{...},developer:{...},agreedPrice,feeRate,platformFee,escrowAmount,developerIncome,status,statusLabel,progress,deliverableRound,milestoneNote,fundedAt,startedAt,deliveredAt,completedAt,cancelledAt,closeReason,createdAt,actions:{canFund,canUpdateProgress,canDeliver,canAccept,canRequestRevision,canCancel,canDispute,canReviewClient,canReviewDeveloper},deliverables:[DeliverableView],timeline:[{time,title,description}],reviewClient?,reviewDeveloper?}`

`DeliverableView`：`{id,round,note,fileUrls,status,statusLabel,submittedBy,submittedAt,reviewNote,reviewedAt}`

### 6.6 评价 Reviews
- `POST /api/projects/{id}/reviews` body `{score,qualityScore,speedScore,serviceScore,tags:["沟通顺畅","交付准时"],comment}`（前提：项目 `COMPLETED` 且本人是双方之一且该方向未评 → 否则 `5005 ALREADY_REVIEWED`）
- `GET /api/users/{id}/reviews?direction=CLIENT_TO_DEVELOPER&page&size` → 分页 `ReviewView`
- `ReviewView`：`{id,projectId,projectTitle,direction,directionLabel,score,qualityScore,speedScore,serviceScore,tags,comment,fromUser:{id,nickname,avatarUrl},toUser:{id,nickname,avatarUrl},createdAt}`
- 评价写入后重算对方 `dev_rating_avg/count` 或 `client_rating_avg/count`（简单平均，保留 2 位）。

### 6.7 钱包 Wallet
| 方法 | 路径 | 请求 |
|---|---|---|
| GET | `/api/wallet` | — → `{balance,frozenAmount,totalIncome,totalExpense,withdrawableAmount,levelName,withdrawFeeRate,feeDiscountLabel}` |
| GET | `/api/wallet/transactions` | query `type,page,size` → `TransactionView{id,txnNo,type,typeLabel,direction,amount,balanceAfter,frozenAfter,status,remark,projectId,createdAt}` |
| POST | `/api/wallet/recharge` | `{amount,method}` |
| POST | `/api/wallet/withdraw` | `{amount,method,accountInfo,realName}` |
| GET | `/api/wallet/withdrawals` | 分页 `WithdrawView` |

> **参数形态锁死**：所有写接口一律 `application/json` body（旧项目 `@RequestParam` 与前端 JSON 错配导致全线 400 的坑，此处禁止 `@RequestParam` 传业务数据；仅分页/筛选 query 用 GET 参数）。

### 6.8 消息与通知
- `GET /api/conversations` → `[{id,conversationType,refId,refTitle,peer:{id,nickname,avatarUrl},lastMessage,lastMessageAt,unreadCount}]`
- `POST /api/conversations` `{conversationType,refId}` → 创建或返回既有
- `GET /api/conversations/{id}/messages?before=&size=20` → `[{id,senderId,senderName,senderAvatar,content,fileUrls,isRead,createdAt,mine}]`
- `POST /api/conversations/{id}/messages` `{content,fileUrls}`
- `PUT /api/conversations/{id}/read`
- `GET /api/notifications?type=&unreadOnly=&page=&size=`；`PUT /api/notifications/{id}/read`；`PUT /api/notifications/read-all`；`DELETE /api/notifications/{id}`
- `GET /api/notifications/stream`（**SSE 实时推送**，`text/event-stream`，token 经 query `?token=` 传递并校验）— 技术亮点。

### 6.9 用户与资料
- `GET /api/users/{id}` → 公开 `UserView`
- `GET /api/developers?q&category&minRating&sort(rating|orders|growth)&page&size` → 开发者列表（真实落库数据）
- `PUT /api/users/me` `{nickname,phone,city,bio,skills,yearsOfExperience,avatarUrl}`
- `POST /api/users/me/password` `{oldPassword,newPassword}`
- `POST /api/users/me/realname` `{realName,idCardNo}` → `PENDING`（管理员审核）
- `POST /api/users/me/checkin` → `+5` 成长值（一天一次）
- `GET /api/users/me/growth` → `{growthValue,level,levelName,nextLevelThreshold,progressPercent,completedCount,fiveStarCount,feeDiscount,benefits:[...]}`
- `POST /api/files`（multipart `file`）→ `{url,name,size}`，存 `${app.upload.dir}`，URL `/api/uploads/{filename}`

### 6.10 管理后台 Admin（均需 `ADMIN`）
- `GET /api/admin/stats` → 看板：`{totalUsers,totalClients,totalDevelopers,totalRequirements,openRequirements,totalProjects,activeProjects,completedProjects,gmv,platformRevenue,pendingWithdrawAmount,pendingModeration,pendingRealname,pendingDisputes,categoryDistribution:[{name,value}],trend:[{date,count,amount}]}`
- `GET /api/admin/requirements?status&q&page&size`；`POST /api/admin/requirements/{id}/approve`；`POST /api/admin/requirements/{id}/reject {reason}`
- `GET /api/admin/users?role&status&q&page&size`；`PUT /api/admin/users/{id}/status {status}`；`GET /api/admin/realname/pending`；`POST /api/admin/users/{id}/realname/approve`；`POST /api/admin/users/{id}/realname/reject {reason}`
- `GET /api/admin/withdrawals?status&page&size`；`POST /api/admin/withdrawals/{id}/approve`；`POST /api/admin/withdrawals/{id}/reject {remark}`
- `GET /api/admin/disputes?status&page&size`；`GET /api/admin/disputes/{id}`；`POST /api/admin/disputes/{id}/resolve {resolution,refundAmount,releaseAmount,note}`
- `GET /api/admin/projects?status&q&page&size`；`GET /api/admin/transactions?userId&type&page&size`
- `GET /api/admin/settings`；`PUT /api/admin/settings {platformFeeRate,autoReview,withdrawMinAmount,withdrawFeeRate}`

---

## 7. 前端设计（Vue 3 SPA）

### 7.1 原则
- **零 mock**：任何页面不得内嵌写死数据。空态必须显示"暂无数据"引导（而不是假卡片）。
- 单一 SPA + Vue Router，登录态由 Pinia + localStorage(`itgig_token`) 维持；Axios 拦截器统一注入 Bearer、统一解包 `data`、401 跳登录、业务错误 `ElMessage.error`。
- 中文界面；金额显示 `¥1,234.56`；时间 `fromNow` 相对显示 + 绝对提示。
- 视觉：专业交易平台质感，避免"AI 通用脸"。要求：自定义设计令牌（主色、圆角、阴影、间距刻度统一）、明确的层级与信息密度、卡片栅格自适应、页面转场动画克制。使用 `frontend-design` 技能指导。**响应式**：≥1200 三栏/宽栅格，768–1199 折叠侧栏，<768 移动优先抽屉导航。

### 7.2 路由与页面
```
/                       首页（游客可见：平台数据、最新需求、优质开发者、分类导航）
/login  /register       认证
/requirements           需求大厅（筛选/排序/分页/搜索）
/requirements/:id       需求详情 + 投标入口 + 该需求会话
/requirements/new       发布需求（CLIENT）
/me/requirements        我的需求（管理/撤回/查看投标 → 选标）
/developers             开发者市场（榜单/筛选）
/developers/:id         开发者主页（技能、等级、评价列表、案例）
/proposals              我的投标（DEVELOPER，可编辑/撤回）
/projects               我的项目（客户视角/开发者视角双 Tab，状态筛选）
/projects/:id           项目工作台（状态机时间轴、托管付款、进度、交付物、验收、纠纷、聊天）
/projects/:id/review    评价提交
/wallet                 钱包（余额/冻结/收支/交易流水/充值/提现）
/growth                 我的等级与成长值（进度、权益、签到、规则说明）
/messages               消息中心（会话列表 + 聊天窗 + 未读）
/notifications          通知中心
/profile                个人中心（资料、实名、改密、头像）
/settings               账号设置
/admin                  管理后台（独立布局：Dashboard/需求审核/用户管理/实名审核/提现审核/纠纷仲裁/项目与流水/平台参数）
```
状态机在前端只做**按钮显隐**，判定依据一律来自后端 `ProjectView.actions.*` 布尔字段（前端不得自行推断状态组合，避免旧项目"各写各的"问题）。

### 7.3 关键交互必须真实可用
1. 发布需求 → 落库 → 出现在需求大厅。
2. 开发者投标 → 客户在"我的需求"看到投标列表（含开发者等级/评分）→ 选标 → 生成订单。
3. 客户钱包余额不足时引导充值（沙箱）→ 充值到账 → 托管付款 → 订单进入进行中。
4. 开发者更新进度、上传交付物 → 客户要求修改 → 重新交付 → 客户验收 → **资金自动分账**，双方钱包与流水同步变化。
5. 双向互评 → 开发者评分、等级、完成数上升，可在开发者主页看到。
6. 开发者提现 → 管理后台审核通过 → 余额与冻结正确扣减。
7. 纠纷发起 → 管理后台仲裁 → 托管资金守恒分账。
8. 聊天/通知实时更新（SSE 优先，轮询兜底）。

---

## 8. 种子数据（演示必须"打开即有内容"，这是旧项目最严重的缺失之一）

`DataSeeder`（幂等：`userRepository.count() > 0` 则跳过）在启动时写入，**全链路通过真实服务方法产生**（发布→审核→投标→选标→托管→交付→修改→验收→评价→提现→审核），因此数量与状态分布与账本天然自洽。启动日志 `[DataSeeder] 种子自检汇总` 为唯一权威口径，实测值如下：

- 用户 **15** 个：密码统一 `123456`（BCrypt），含
  - `admin`（`ADMIN`）/ `platform`（平台收益账户，记手续费收入）
  - 客户 `client01`–`client05`（5 个，nickname 为公司名）
  - 开发者 `dev01`–`dev08`（8 个，等级覆盖 Lv1–Lv6；`dev01` 保持未实名用于演示投标拦截）
- 需求 **12** 条：`OPEN=3`（R2/R5/R6，在标中）/ `PENDING_REVIEW=2`（R3/R4，演示人工审核）/ `ASSIGNED=5`（R7–R10、R12）/ `COMPLETED=1`（R11）/ `REJECTED=1`（R1）；分类覆盖 8 类，标签真实。
- 投标 **20** 条：`SUBMITTED=12` / `ACCEPTED=6` / `REJECTED=1`（选标后同需求其他在标单自动落标）/ `WITHDRAWN=1`；一人一标（DB 唯一约束）。
- 项目 **6** 个：`PENDING_FUNDING=1` / `IN_PROGRESS=2` / `DELIVERED=1` / `COMPLETED=1` / `DISPUTED=1`，抽成率随开发者等级折扣并在成交时快照，价格与收入由结算服务同源计算。
- 交付物 **4**、评价 **2**（仅 COMPLETED 项目的双向各 1 条，重复评价必为 5005，故种子不批量造评价）、提现 **3**（`PENDING=1`/`APPROVED=1`/`REJECTED=1`）、充值订单 **3**（`PAID=1`/`PENDING=1`/`REJECTED=1`，见 §11.7）、纠纷 **1**、会话 **3** 与消息 **18**、通知 **115**、钱包流水 **20**、`user_growth` 全员、`platform_settings` **10** 键（§4.15 的 5 个 + §11.2 的 5 个）。
- 平台参数按 §4.15 与 §11.2（默认 `exchangeRate=10`、`rechargeMin=100`、`withdraw.min.amount=1000` 资源点、`sandboxAutoConfirm=true`、`wechatQrUrl` 空）。
> 种子数据必须通过真实服务方法生成资金类记录（或保证数值与账本严格一致），不能出现"余额与流水对不上"的穿帮。

---

## 9. 测试与验收

- 后端单元/集成测试（JUnit 5 + Spring Boot Test + H2 内存库，`@SpringBootTest` 全量上下文，共 9 类 58 例，
  全部继承 `BaseIntegrationTest`；逐类结果与逐条用例见 `docs/05-测试报告.md`）：
  1. `ProjectStateMachineTest`：所有合法流转通过、非法流转 5001/409。
  2. `SettlementServiceTest`：抽成计算、HALF_UP 精度、托管守恒、退款、仲裁分账守恒。
  3. `WalletServiceTest`：余额不足、负数拒绝、账本条数；提现门槛按 5004→2003→5002 顺序拦截且不触碰钱包，并断言实名后同一笔金额立即可提（§12.7）。
  4. `AuthAndOwnershipTest`：未带 token 401；A 不能改 B 的需求/读 B 的钱包/会话（断言 403）。
  5. `RealnameGateTest`：未实名投标 403（提现同码不同文案，见 §12.7）。
  6. `ReviewOneShotTest`：重复评价 5005。
  7. `PointConversionTest`：`toCny/toPoints` 的 HALF_UP 精度、汇率快照不漂移、视图 `unit=POINT` 口径（§11.4）。
  8. `RechargeOrderTest`：充值订单不动钱包、沙箱确认到账、越权与开关关闭拦截（§11.7）。
  9. `EscrowAutoAcceptTest`：托管超时自动验收与人工验收等价、计时重置、开关与后台参数即时生效（§12.6）。
- **一致性与并发防护的诚实口径**：本项目**未**使用 `@Version` 乐观锁或 `@Lock(PESSIMISTIC)` 悲观锁
  （全主源码检索零命中），资金安全依赖三条纪律而非数据库锁——
  (a) **单写入口**：所有钱包字段写（`setBalance`/`setFrozenAmount`/`setTotalIncome`/`setTotalExpense`）
  全部收敛在 `WalletService` 一个类内，服务层外无任何直改路径；
  (b) **事务边界**：每笔资金变更是一个 `@Transactional` 方法，账本写入与余额变更同事务，失败整体回滚；
  (c) **不变量断言**：`assertInvariants` 在每次写后检查余额/冻结非负（破坏则 5002 回滚），
  `assertEscrowConservation` 校验「托管冻结 = 应付 + 抽成」守恒（破坏则 5003 回滚）。
  因此本节不再声称存在并发压测类，答辩时按上述机制如实表述。
- **端到端闭环验收**（我执行，curl + 前端浏览器）：注册→发布→审核→投标→选标→充值→托管→进度→交付→要求修改→重交付→验收→结算→互评→提现→后台审核，全程校验钱包数字。
- 禁止交付"点了报错"的按钮：每个前端按钮必须对应一个已验证可用的后端接口。

---

## 10. 交付物清单
1. `itgig-platform/backend` 打包后直接起（H2 文件库 + 种子数据）。**Windows 中文路径下禁用 `mvn spring-boot:run`**（Maven argfile 以 GBK 写入，`@target\...argLine` 读取时中文路径乱码导致 fork 失败），标准命令固定为：
   ```
   mvn -B -f <绝对路径>\backend\pom.xml -DskipTests package
   cd <绝对路径>\backend && java -jar target\itgig-backend.jar
   ```
   `cwd` 必须是 `backend`，否则相对路径 `./data/itgig` 的 H2 文件库会落在别处。JDK 需 Java 17+（实测 Java 21 运行通过，`pom` 目标版本为 17）。
2. `itgig-platform/frontend` `npm install && npm run dev` 直接起，`npm run build` 通过。
3. `docs/`：SPEC.md、01-系统架构与技术选型、02-数据库设计（含 ER 说明）、03-接口文档、04-核心算法与状态机、05-测试报告、06-部署运行手册、07-答辩要点与亮点陈述。
4. `scripts/`：一键启动（含 MySQL 切换说明）。
5. 根 `README.md`：项目定位、快速开始、账号清单（`admin/123456` 等）、闭环演示脚本步骤。

---

# 11. AMENDMENT v2.1 —— 资源点（Resource Point）货币体系

> **优先级最高：本节与 §4/§5/§6/§7/§8 任何表述冲突时，一律以本节为准。**
> 用户明确要求：平台内部使用专用「资源点」计价，`1 元人民币 = 10 资源点`（汇率可后台配置），
> 充值通过站长**微信收款码**图片完成，站内所有价格以资源点管理与展示，且资源点**可随时换回（提现）**。

## 11.1 单位语义重定义（改动最小、风险最低的方案）

- **所有 `DECIMAL(12,2)` 金额列（余额、冻结、预算、报价、托管、手续费、流水金额）的计量单位由「元」改为「资源点」**，
  列名、Java 字段名、既有结算与守恒算法**全部不变**，仅语义与展示文案变化。
- 因此 §5.2 / §5.6 的冻结、放款、退款、仲裁守恒公式原样成立，无需重写。
- 人民币只出现在三处：充值订单（点→元计价）、提现单（点→元计价）、以及展示层换算提示。
- §5.3 成长值公式随单位重标定：完成项目 `50 + min(450, floor(points / 1000) * 5)`（1000 点 = ¥100 档 +5），
  保证与 v2.0 相同的数量级（例：¥800 报价 → 8000 点 → 50 + 40 = 90）。

## 11.2 新增/变更配置项（`platform_settings`，§4.15 追加）

| config_key | 默认值 | 含义 |
|---|---|---|
| `point.exchange.rate` | `10` | 1 元 = N 资源点，N ∈ [1,1000]，两位小数；管理员可改 |
| `point.recharge.min` | `100` | 单笔充值下限（资源点） |
| `point.recharge.options` | `100,500,1000,3000,5000,10000` | 前端快捷充值档位（资源点，逗号分隔） |
| `point.wechat.qr.url` | `/api/uploads/wechat-qr-demo.png` | 微信收款码图片 URL（后台上传真实码，走 `POST /api/files`）；默认值指向 `DemoAssetInitializer` 启动时幂等生成的**演示占位图**，仓库不携带任何真实收款码 |
| `point.sandbox.auto.confirm` | `true` | 沙箱开关：为 `true` 时用户可自助确认到账；为 `false` 时必须管理员审核 |
| `withdraw.min.amount` | `1000` | **单位改为资源点**（原 100 元 → 1000 点） |
| `withdraw.fee.rate` | `0.01` | 手续费率，按资源点计 |

## 11.3 新增表 `recharge_orders`（§4 第 16 张表）

`id, order_no(40,UQ), user_id, points DECIMAL(12,2), exchange_rate DECIMAL(8,2)（下单时汇率快照）, amount_cny DECIMAL(12,2), status, pay_channel(20) DEFAULT 'WECHAT_QR', qr_url(255), note(255), confirmed_by(20), paid_at, created_at, updated_at`

- `RechargeOrderStatus`（新增枚举，§3 追加）：`PENDING 待支付` / `PAID 已到账` / `REJECTED 已驳回` / `CLOSED 已关闭`。
- `confirmed_by`：`USER_SANDBOX`（沙箱自助确认） / `ADMIN`（管理员审核）。
- 汇率快照的意义：管理员调整汇率后，历史订单的元金额与点金额仍然自洽（答辩可讲的点）。
- 账本复用 `TransactionType.RECHARGE / IN`，`remark = 'SANDBOX:WECHAT_QR:' + orderNo`（管理员审核通过时为 `ADMIN:WECHAT_QR:' + orderNo`）。

## 11.4 换算与充值/换回算法（全部 `RoundingMode.HALF_UP`，保留 2 位）

```
toCny(points) = round(points / rate, 2)
toPoints(cny) = round(cny * rate, 2)
```
1. **创建充值订单** `POST /wallet/recharge-orders {points}`
   - `points ≥ point.recharge.min`，否则 `400` + 新增错误码 `5007 INVALID_RECHARGE_AMOUNT`
     （另新增 `5008 RECHARGE_SANDBOX_DISABLED 409`：沙箱自助到账被关闭时确认接口返回）。
     注意 `5006` 已被 `ALREADY_CHECKED_IN` 占用，禁止复用。
   - 读当前 `point.exchange.rate` 存快照，`amountCny = toCny(points)`；状态 `PENDING`；`qrUrl` 取当前配置的收款码。
   - **不动钱包、不写账本**（钱还没进来，这是旧项目"凭空加钱"缺陷的正面修正）。
2. **沙箱自助确认** `POST /wallet/recharge-orders/{id}/confirm`
   - 前置：`point.sandbox.auto.confirm = true` ∧ 本人订单 ∧ 状态 `PENDING`；否则 `409 / 5001 INVALID_STATE_TRANSITION`。
   - 到账：`balance += points`、`total_expense += points`、写 `RECHARGE/IN` 账本、订单 → `PAID`、`paid_at=now`、`confirmed_by=USER_SANDBOX`。
   - 幂等：同一订单二次确认必须 409（测试覆盖）。
3. **管理员审核**：`POST /admin/recharge-orders/{id}/approve` 同步骤 2 但 `confirmed_by=ADMIN`；`.../reject {remark}` → `REJECTED`，无资金动作。
4. **用户主动关闭**：`POST /wallet/recharge-orders/{id}/cancel`，仅 `PENDING` 且本人 → `CLOSED`。
5. **资源点换回（提现）** `POST /wallet/withdraw {points, method, accountInfo, realName}`
   - 前置：`points ≥ withdraw.min.amount` ∧ `points ≤ balance` ∧ 已实名。可见错误码顺序固定为 5004 → 2003 → 5002，实名门槛拦在任何资金写入之前（细则见 §12.7）。
   - `feePoints = round(points × withdrawFeeRate, 2)`（等级免手续费则为 0）
   - `actualPoints = points − feePoints`
   - `amountCny = toCny(points)`、`actualCny = toCny(actualPoints)`
   - 资金动作与 v2.0 §5.6 完全一致（按**资源点**冻结/出金/退回），提现单额外存 `exchange_rate` 快照与 `amount_cny`。

## 11.5 API 契约增补与变更（在 §6 基础上增量，命名逐字锁定）

**`WalletView` 追加字段**（原字段含义变为资源点）：
```
{ ...原字段, exchangeRate, balanceCny, frozenCny, unit: "POINT", unitLabel: "资源点" }
```

**`TransactionView` 追加字段**：`amountCny`（按当前汇率展示用换算值）。

**公共换算接口**：`GET /api/wallet/exchange-rate` → `{rate, unitLabel, cnySymbol, rechargeMin, redeemMin, rechargeOptions:[100,500,...], wechatQrUrl, sandboxAutoConfirm}`（登录可用，前端启动后缓存）。

**`RechargeOrderView`**：`{id, orderNo, points, exchangeRate, amountCny, status, statusLabel, payChannel, qrUrl, note, confirmedBy, paidAt, createdAt}`

| 方法 | 路径 | 请求 / 响应 |
|---|---|---|
| POST | `/api/wallet/recharge-orders` | `{points}` → `RechargeOrderView` |
| GET | `/api/wallet/recharge-orders?status=&page=&size=` | 分页 `RechargeOrderView` |
| POST | `/api/wallet/recharge-orders/{id}/confirm` | → `RechargeOrderView`（沙箱确认到账） |
| POST | `/api/wallet/recharge-orders/{id}/cancel` | → `RechargeOrderView` |

**`WithdrawView` 变更**（破坏性，前端必须同步）：
```
{id, points, feePoints, actualPoints, exchangeRate, amountCny, actualCny,
 method, methodLabel, accountInfo, realName, status, statusLabel, txnNo, adminRemark, createdAt, processedAt}
```
提现申请体由 `{amount,...}` 改为 `{points, method, accountInfo, realName}`。

**Admin 增补**：
- `GET /api/admin/recharge-orders?status=&q=&page=&size=` → 分页 `RechargeOrderView`（额外含 `user:{id,nickname}`）
- `POST /api/admin/recharge-orders/{id}/approve` / `POST /api/admin/recharge-orders/{id}/reject {remark}`
- `SettingsView` 追加：`exchangeRate, rechargeMin, rechargeOptions, wechatQrUrl, sandboxAutoConfirm`
- `UpdateSettingsRequest` 追加同名 5 字段（`exchangeRate ∈ [1,1000]`、`rechargeMin ≥ 1`、`wechatQrUrl` 可为空串、`rechargeOptions` 逗号分隔字符串）
- `AdminStatsView` 追加：`totalPointsInCirculation`（全体用户 `balance + frozen` 之和）、`pendingRechargeAmount`（`PENDING` 充值单点数合计）、`rechargedPoints`（`PAID` 合计）

## 11.6 前端改造要求（Vue 3）

- 新增全局组件 `PointsText.vue`：主展示 `1,200 点`，次级灰字 `≈ ¥120.00`；`size`(lg/md/sm)、`showCny` 可配。**替换站内所有 `MoneyText` 用法**，价格表单统一 label「资源点」。
- 新增 Pinia store `usePointStore`（缓存 §11.5 换算配置，登录后拉取，游客态用默认 `rate=10`）。
- 需求发布、投标报价、项目托管、纠纷索赔等**所有输入框**单位改为资源点，并在输入框下方实时提示 `≈ ¥x.00`。
- `/wallet` 重构成三块：
  1. 资产卡（可用/冻结/累计收入支出，点 + 元换算）；
  2. **充值面板**：档位快捷按钮 + 自定义点数 → 生成订单 → 展示后台配置的**微信收款码图片** + 订单号 + 应付金额 + 沙箱「我已完成支付，确认到账」按钮 + 明确橙色警示「毕业设计沙箱演示：确认到账为模拟行为，不产生真实资金流转」；收款码未配置时显示占位与提示；
  3. **换回（提现）面板**：输入点数 → 展示手续费、实际到账点数与折算人民币 → 提现申请；下方历史提现单列表使用新 `WithdrawView` 字段。
  4. 底部充值订单列表（状态 + 可确认/关闭操作）。
- `/admin` 新增「充值订单」页（列表 + 通过/驳回）；「平台参数」页新增汇率、充值下限、档位、收款码上传（走 `POST /api/files`）、沙箱开关。
- 全站文案把「元/¥」表述替换为「资源点」，人民币仅作为换算参考值出现。

## 11.7 种子数据调整（覆盖 §8 相关数字）

- 所有预算、报价、托管、余额、流水数字 **× 10** 转成资源点语义（原 ¥800 → 8000 点）。
- 追加 `platform_settings` §11.2 全部键值。
- 追加充值订单 **3 条**：`client01` 一条 `PAID`（对应有 `RECHARGE/IN` 账本，余额自洽）、`client02` 一条 `PENDING`、`client03` 一条 `REJECTED`。
- 收款码：种子值固定为 `DemoAssetInitializer.DEMO_QR_URL`（`/api/uploads/wechat-qr-demo.png`）。该图由后端启动时在 `app.upload.dir` 下幂等生成，画面带 "WECHAT PAY (DEMO)" 与 "DEMO ONLY - NOT A REAL QR CODE" 标注，**不可被扫描、不指向任何真实收款主体**；管理员在「平台参数」上传真实收款码后写库覆盖。前端凭文件名含 `wechat-qr-demo` 判定为演示图，显示琥珀色警示文案；图片加载失败时 `el-image` 的 `#error` 插槽渲染破图兜底 UI。

## 11.8 新增测试（追加到 §9）

7. `RechargeOrderTest`：下单不产生账本；沙箱确认到账且**幂等**（二次确认 409）；关闭后不可确认；`sandbox.auto.confirm=false` 时自助确认被拒。
8. `PointConversionTest`：`toCny/toPoints` 的 HALF_UP 精度；改汇率后旧订单金额不变；提现点数→元的折算与手续费口径一致。

## 11.9 合规与诚实性（写进 README 与钱包页，答辩亦需说明）

预付型虚拟币 + 可反向兑换在真实运营中涉及预付资金监管与「二清」风险。本项目定位为**毕业设计沙箱演示**：
不提供任何真实支付通道接入，充值到账由沙箱确认/管理员审核产生，界面与 README 必须显式声明这一点，
**禁止**伪装成真实收款系统。

---

# 12. AMENDMENT v2.2 —— 托管超时自动验收（执行器补齐，§5.2 闭环收口）

> **优先级最高：本节与 §5.2 / §6.10 / §9 / §11.5 冲突时，一律以本节为准。**
> v2.1 收尾审计发现三处**真实缺陷**（不是文档笔误，而是功能缺失）：
> 1. `escrow.auto.accept.days=7` 只有参数、没有执行器 —— 全后端 `@Scheduled` / `@EnableScheduling` 命中 0，
>    项目一旦进入 `DELIVERED` 就永远不会自动变成 `COMPLETED`，客户的托管资金将无限期冻结；
> 2. 该键不在 `AdminDtos.UpdateSettingsRequest` 中，`SettingsView` 却回显它 —— 管理员**只能看不能改**，
>    只能进 H2 控制台手改 `platform_settings` 表，与「所有平台参数后台可维护」的承诺相悖；
> 3. §11.4.5 的提现前置「已实名」在服务端完全没有落地（前端表单却已禁用），未实名账号可绕过页面把
>    资源点换回人民币 —— 出金合规漏洞，补齐口径见 §12.7。
> 本节记录补齐方案与锁定口径。

## 12.1 执行器（新增第 10 个包 `task`）

`com.itgig.task.EscrowAutoAcceptJob`：

- `@Component` + `@ConditionalOnProperty(prefix="app.escrow", name="scheduling-enabled", havingValue="true", matchIfMissing=true)`
  —— 开关关闭时**根本不注册**该 Bean，而不是注册后判断（避免调度线程池里留空任务）。
- `@Scheduled(cron = "${app.escrow.auto-accept-cron:0 15 3 * * *}")`，默认每天 03:15 跑一轮。
- `ItGigApplication` 追加 `@EnableScheduling`。
- 任务体只做三件事：委托 `ProjectService.autoAcceptExpired()` → 有处理则 `log.info`、无则 `log.debug` →
  **`catch (Exception)` 记 `log.error` 后返回**，单轮异常绝不冒泡，下一轮照常重试。
- 定时链路**绝不读取 `CurrentUser`**（无请求上下文），这也是 `completeInternal` 必须把「谁在操作」做成参数、
  而不能从 SecurityContext 反查的原因。

## 12.2 服务层算法（`ProjectService.autoAcceptExpired()`，逐条锁定）

```
days = settingsService.escrowAutoAcceptDays()        // 读 platform_settings，默认 7
if (days <= 0) return 0                              // 0 = 关闭自动验收，仅保留人工验收
stale = repo.findByStatusAndDeliveredAtBeforeOrderByIdAsc(DELIVERED, now − days)
for (p : stale) completeInternal(p, "客户超过 N 天未验收，系统自动验收放款", auto = true)
return stale.size()
```

1. **只扫 `DELIVERED`**。`IN_PROGRESS` / `REVISION` 即便 `delivered_at` 有历史残留也绝不触发（测试第 4 项专门硬塞残留值验证）。
2. `ORDER BY id ASC` 保证多笔候选的处理顺序稳定，日志与测试断言可复现。
3. **计时锚点是 `delivered_at`，而每次「重新交付」都会刷新它** —— 因此「要求修改」后计时器自动重置，
   客户重新获得完整 N 天验收窗口（测试第 3 项：交付 30 天后要求修改 + 二轮交付 → 本轮 0 笔）。
4. 放款走**与人工验收完全相同的** `completeInternal(p, note, auto)`：结算守恒断言、交付物归档、
   `COMPLETED`、`completed_projects` 统计、成长值、需求完结、双方通知全部复用，**资金路径零分叉**。
   自动与人工的唯一区别是 `note` 文案与 `auto=true` 时额外告知客户「如对结果有异议可联系平台申诉」。
5. 生产语义本就是**全表扫描**（平台级定时任务，不能按某个用户过滤），因此测试必须显式处理跨用例数据污染（见 12.6）。
6. 通知与备注文案严禁出现「元」，单位一律「资源点」（§11.1）。

## 12.3 配置项（`application.yml`）

```yaml
app:
  escrow:
    scheduling-enabled: true            # 关掉就没有自动验收，托管资金只等人工
    auto-accept-cron: "0 15 3 * * *"    # 可覆盖；演示时可临时改成 "0 */2 * * * *" 现场看效果
```

## 12.4 API 契约变更（覆盖 §6.10 3.11.22 与 §11.5「Admin 增补」）

- `UpdateSettingsRequest` 由 9 字段扩为 **10 字段**，追加
  `@NotNull @Min(0) @Max(365) Integer escrowAutoAcceptDays`（0 表示关闭自动验收）。
  越界/缺失 → `400` + `code=1001 VALIDATION_FAILED`。
- `SettingsView` 字段集**不变**（`escrowAutoAcceptDays` 原本就在，此前是只读回显）。
- `PlatformSettingsService.update()` 对应追加一次 `put(KEY_ESCROW_AUTO_ACCEPT_DAYS, ...)`，描述写「交付后自动验收放款天数（0 关闭）」。
- 前端 `/admin/settings`：该参数从「只读参数」卡迁入可编辑表单（`el-input-number`，0~365 整数，右侧同步展示「N 天 / 已关闭」），
  原只读卡改写为「参数生效范围」说明卡；保存确认弹窗必须回显本次生效的自动验收口径。

## 12.5 新增测试（追加到 §9 / §11.8）

9. `EscrowAutoAcceptTest`（**6 项**）：未超时跳过 → 超时自动验收并校验资金守恒/交付物归档/`PLATFORM_FEE` 流水 →
   要求修改重置计时 → 只扫 `DELIVERED` → `days=0` 关闭 → 管理端可写 + 越界 400。
   集成测试总数 51 → **57**（9 个测试类；§12.7 补提现门槛用例后为 58）。

**测试隔离纪律（踩坑记录，必须保留）**：所有集成测试共用同一个 `jdbc:h2:mem:itgig_test`，服务层结算事务**提交后不回滚**，
其它测试类遗留的 `DELIVERED` 项目会被本类的超时扫描一并捞走放款（首轮实测 `notExpiredIsSkipped` 期望 0 实得 1）。
处理方式：扫描类用例开头先调用一次 `drainStaleDeliveries()`（即空跑 `autoAcceptExpired()`）把历史残留排干净，
再从干净状态断言**精确计数**；同时在 `BaseIntegrationTest` 固定 `app.escrow.scheduling-enabled=false`，
杜绝定时线程与用例并发抢数据。**禁止**为了让断言通过而把扫描范围改成按用户过滤 —— 那是在掩盖生产语义。

## 12.6 同期收尾

`DisputeService` 仲裁结果通知文案残留「元」已统一改为「资源点」（§11.1 单位语义的最后遗漏）。

## 12.7 提现实名前置（锁定 §11.4.5 的最后一道缺口）

§11.4.5 早已写明提现前置为 `points ≥ withdraw.min.amount` ∧ `points ≤ balance` ∧ **已实名**，
实现只落了前两条：`applyWithdraw` 把请求里的 `realName` 原样存进提现单，却从不与账号的
`realnameStatus` 做任何校验。前端 `WalletView.vue` 反而已经用 `realnameVerified` 禁用了整个提现表单——
即「UI 承诺了、服务端没兑现」，任何绕过页面的调用都能让未实名账号把资源点换回人民币。
这与 §74 / §11.9 的合规边界冲突，因此本批与自动验收同期补齐，**改实现、不改契约**：

1. **门槛位置**：在「下限校验之后、余额校验与任何资金写入之前」。因此错误码的可见顺序固定为
   5004（下限）→ 2003（实名）→ 5002（余额），未实名账号既不会被扣减 `balance`，也不会留下
   `WITHDRAW_HOLD` 流水——这条不变量由测试显式断言（流水条数在拦下前后一致）。
2. **判定式**：`userRepository.findById(userId)` 取 `User`，`realnameStatus != VERIFIED` →
   `REALNAME_REQUIRED`（HTTP 403）。用户不存在 → 3001（提现链路里注册即建钱包，此分支实际不可达，见 `docs/03` §6 第 11 项）。
3. **文案**：`REALNAME_REQUIRED` 的默认文案是「请先完成实名认证后再投标」，只适用于投标入口；
   提现入口必须显式传自定义 message「请先完成实名认证后再申请提现」，禁止复用默认文案误导用户。
4. **同源约束**：投标（`ProposalService.bid`）与提现（`WalletService.applyWithdraw`）是全站仅有的两处
   2003 出口，判定式一致、语义一致（「资金/商业动作的合规前置」），其余接口不得新增。
5. **测试**：`WalletServiceTest` 的提现门槛用例覆盖「未实名 2003 → 实名后同一笔请求即可通过」的闭环，
   并保留 5004/5002 的原有断言；种子账号中 `dev01` 保持未实名，正是为了让端到端演示能看到这道拦截。
   该类由 6 项增至 **7 项**（新增 `withdrawGateLiftsAfterRealname`），集成测试总数 57 → **58**
   （surefire 实测 `Tests run: 58, Failures: 0, Errors: 0, Skipped: 0`，分项 7/6/4/6/6/7/6/9/7）。

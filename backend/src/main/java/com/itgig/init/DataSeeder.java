package com.itgig.init;

import com.itgig.common.BusinessException;
import com.itgig.common.ErrorCode;
import com.itgig.domain.entity.Project;
import com.itgig.domain.entity.Proposal;
import com.itgig.domain.entity.RechargeOrder;
import com.itgig.domain.entity.Requirement;
import com.itgig.domain.entity.User;
import com.itgig.domain.enums.AccountStatus;
import com.itgig.domain.enums.ConversationType;
import com.itgig.domain.enums.NotificationType;
import com.itgig.domain.enums.RealnameStatus;
import com.itgig.domain.enums.RequirementCategory;
import com.itgig.domain.enums.Role;
import com.itgig.domain.enums.WithdrawMethod;
import com.itgig.domain.entity.UserRole;
import com.itgig.domain.entity.WalletTransaction;
import com.itgig.domain.entity.WithdrawalRequest;
import com.itgig.dto.ChatDtos;
import com.itgig.dto.ProjectDtos;
import com.itgig.dto.ProposalDtos;
import com.itgig.dto.RequirementDtos;
import com.itgig.dto.AuthDtos;
import com.itgig.dto.UserDtos;
import com.itgig.dto.WalletDtos;
import com.itgig.repository.ChatMessageRepository;
import com.itgig.repository.ConversationRepository;
import com.itgig.repository.RechargeOrderRepository;
import com.itgig.repository.NotificationRepository;
import com.itgig.repository.ProjectDeliverableRepository;
import com.itgig.repository.ProjectRepository;
import com.itgig.repository.ProposalRepository;
import com.itgig.repository.RequirementRepository;
import com.itgig.repository.ReviewRepository;
import com.itgig.repository.UserRepository;
import com.itgig.repository.UserRoleRepository;
import com.itgig.repository.WalletRepository;
import com.itgig.repository.WalletTransactionRepository;
import com.itgig.repository.WithdrawalRequestRepository;
import com.itgig.security.SecurityPrincipal;
import com.itgig.service.AdminService;
import com.itgig.service.AuthService;
import com.itgig.service.ChatService;
import com.itgig.service.DisputeService;
import com.itgig.service.GrowthService;
import com.itgig.service.NotificationService;
import com.itgig.service.PlatformSettingsService;
import com.itgig.service.ProjectService;
import com.itgig.service.ProposalService;
import com.itgig.service.RechargeOrderService;
import com.itgig.service.RequirementService;
import com.itgig.service.ReviewService;
import com.itgig.service.UserService;
import com.itgig.service.WalletService;
import lombok.RequiredArgsConstructor;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * SPEC §8 + §11（AMENDMENT v2.1）种子数据初始化（幂等：库内已有用户即跳过）。
 * 金额语义 = 资源点（§11.1）：原 §8 的“元”数值统一 ×10（1 元 = 10 点），演示充值必须走 recharge_orders。
 *
 * 关键业务约束（全部走真实服务方法生成，禁止手工 INSERT，保证“账实一致”）：
 * 1. 管理员不可自注册（AuthService 禁 ADMIN），故 admin/platform 采用直接建号 + BCrypt("123456")；
 *    platform 为平台抽成收益账户（WalletService.platformWallet 按用户名锁定）。
 * 2. 需求免审开关 platform.requirement.autoReview：先关（产出 2 条 PENDING_REVIEW，其中 1 条被驳回），
 *    再开（其余需求发布即 OPEN）。
 * 3. 投标走 ProposalService.bid：实名门槛(2003)/不可自投(4007)/一人一标(4005) 全部真实生效，
 *    dev01 保持未实名、不参与投标（端到端链路会演示 2003 拦截）。
 * 4. 选标 → 托管付款 → 进度 → 交付 → 要求修改 → 再交付 → 验收 → 结算的每一步都会产生
 *    wallet_transactions 账本，余额/冻结由 WalletService 不变量断言守恒（5002/5003）。
 * 5. 评价仅允许 COMPLETED 项目且双向各一次（5005）——SPEC §8 要求“评价 6 条”在项目数=6、
 *    COMPLETED=1 的前提下不可能成立（1 个完成项目最多 2 条评价），本种子按可生成上限落 2 条，
 *    偏差在交付报告中披露，不伪造穿帮数据。
 * 6. 身份一律来自 SecurityContext：种子上下文模拟 JwtAuthFilter 注入 Authentication，
 *    每个动作前 as(username) 绑定、结束即 clear，服务层取到的“当前用户”与线上一致。
 */
@Component
@RequiredArgsConstructor
public class DataSeeder implements ApplicationRunner {

    private static final Logger log = LoggerFactory.getLogger(DataSeeder.class);

    private final UserRepository userRepository;
    private final UserRoleRepository userRoleRepository;
    private final WalletRepository walletRepository;
    private final WalletTransactionRepository txnRepository;
    private final RequirementRepository requirementRepository;
    private final ProposalRepository proposalRepository;
    private final ProjectRepository projectRepository;
    private final ProjectDeliverableRepository deliverableRepository;
    private final ReviewRepository reviewRepository;
    private final WithdrawalRequestRepository withdrawRepository;
    private final ConversationRepository conversationRepository;
    private final ChatMessageRepository chatMessageRepository;
    private final NotificationRepository notificationRepository;
    private final RechargeOrderRepository rechargeOrderRepository;

    private final AuthService authService;
    private final UserService userService;
    private final RequirementService requirementService;
    private final ProposalService proposalService;
    private final ProjectService projectService;
    private final DisputeService disputeService;
    private final ReviewService reviewService;
    private final WalletService walletService;
    private final GrowthService growthService;
    private final ChatService chatService;
    private final NotificationService notificationService;
    private final PlatformSettingsService settingsService;
    private final AdminService adminService;
    private final RechargeOrderService rechargeOrderService;
    private final PasswordEncoder passwordEncoder;

    @Override
    public void run(ApplicationArguments args) {
        if (userRepository.count() > 0) {
            log.info("[DataSeeder] 库中已有 {} 个用户，跳过种子（幂等）", userRepository.count());
            return;
        }
        try {
            seedAll();
            selfCheck();
        } catch (Exception e) {
            // 种子失败必须显性暴露：宁可看到堆栈也不要半套脏数据
            log.error("[DataSeeder] 种子数据生成失败，请检查上方业务日志定位断点", e);
        } finally {
            SecurityContextHolder.clearContext();
        }
    }

    // ==================================================================
    // 主流程
    // ==================================================================

    private void seedAll() {
        log.info("[DataSeeder] ===== 开始生成 SPEC §8 种子数据 =====");

        // ---------- 0. 平台参数（§4.15 五键 + §11.2 资源点五键；autoReview 先关闭以产出待审需求） ----------
        settingsService.put(PlatformSettingsService.KEY_FEE_RATE, "0.10", "平台抽成率");
        settingsService.put(PlatformSettingsService.KEY_AUTO_REVIEW, "false", "需求是否免人工审核直接上架");
        settingsService.put(PlatformSettingsService.KEY_WITHDRAW_MIN, "1000", "最低提现点数（资源点）");
        settingsService.put(PlatformSettingsService.KEY_WITHDRAW_FEE, "0.01", "基础提现手续费率");
        settingsService.put(PlatformSettingsService.KEY_ESCROW_AUTO_ACCEPT_DAYS, "7", "托管自动验收天数");
        // §11.2 资源点货币体系（AMENDMENT v2.1）
        settingsService.put(PlatformSettingsService.KEY_POINT_EXCHANGE_RATE, "10", "1 元 = 10 资源点");
        settingsService.put(PlatformSettingsService.KEY_POINT_RECHARGE_MIN, "100", "单笔充值下限（资源点）");
        settingsService.put(PlatformSettingsService.KEY_POINT_RECHARGE_OPTIONS,
                PlatformSettingsService.DEFAULT_RECHARGE_OPTIONS, "快捷充值档位（资源点，逗号分隔）");
        // 收款码默认指向程序生成的演示占位图（DemoAssetInitializer 启动时落盘），
        // 正式使用需由管理员在「系统参数」上传真实微信收款码后覆盖本键值。
        settingsService.put(PlatformSettingsService.KEY_POINT_WECHAT_QR_URL,
                DemoAssetInitializer.DEMO_QR_URL, "微信收款码图片 URL");
        settingsService.put(PlatformSettingsService.KEY_POINT_SANDBOX_AUTO_CONFIRM, "true", "沙箱自助确认到账开关");

        // ---------- 1. 管理员与平台账户（注册接口禁 ADMIN，直接建号） ----------
        Long adminId = createAdmin("admin", "admin@itgig.local", "系统管理员", "13900000000", "北京");
        Long platformId = createAdmin(WalletService.PLATFORM_USERNAME, "platform@itgig.local", "平台官方账户", null, "杭州");
        log.info("[DataSeeder] 管理员 admin(id={}) 与平台收益账户 platform(id={}) 创建完成", adminId, platformId);

        // ---------- 2. 五个客户（企业主体） ----------
        Map<String, Long> uid = new LinkedHashMap<>();
        uid.put("client01", registerClient("client01", "client01@itgig.local", "杭州云启网络科技有限公司", "13700000001", "杭州"));
        uid.put("client02", registerClient("client02", "client02@itgig.local", "上海数擎信息科技", "13700000002", "上海"));
        uid.put("client03", registerClient("client03", "client03@itgig.local", "北京星链文化传媒", "13700000003", "北京"));
        uid.put("client04", registerClient("client04", "client04@itgig.local", "深圳极目智能科技", "13700000004", "深圳"));
        uid.put("client05", registerClient("client05", "client05@itgig.local", "广州蔓聚电商", "13700000005", "广州"));

        // ---------- 3. 八个开发者（dev01 未实名 / Lv1~Lv6 覆盖） ----------
        uid.put("dev01", registerDev("dev01", "dev01@itgig.local", "小赵", "13600000001", "西安", List.of("Java", "Spring Boot")));
        uid.put("dev02", registerDev("dev02", "dev02@itgig.local", "沈若彤", "13600000002", "南京", List.of("Vue", "React", "TypeScript")));
        uid.put("dev03", registerDev("dev03", "dev03@itgig.local", "韩启明", "13600000003", "成都", List.of("Python", "推荐算法")));
        uid.put("dev04", registerDev("dev04", "dev04@itgig.local", "陈子墨", "13600000004", "武汉", List.of("小程序", "Java", "MySQL")));
        uid.put("dev05", registerDev("dev05", "dev05@itgig.local", "苏晓岚", "13600000005", "苏州", List.of("数据仓库", "BI", "SQL")));
        uid.put("dev06", registerDev("dev06", "dev06@itgig.local", "罗劲松", "13600000006", "长沙", List.of("运维", "K8s", "监控")));
        uid.put("dev07", registerDev("dev07", "dev07@itgig.local", "江远洲", "13600000007", "重庆", List.of("Flutter", "iOS", "Android")));
        uid.put("dev08", registerDev("dev08", "dev08@itgig.local", "顾天行", "13600000008", "上海", List.of("全栈", "Go", "架构")));

        // ---------- 4. 实名认证（除 dev01 外全部通过；通过即 +200 成长值，真实走服务） ----------
        for (String c : List.of("client01", "client02", "client03", "client04", "client05")) {
            verifyRealname(uid.get(c), c.equals("client01") ? "周正阳" : "法人" + c);
        }
        Map<String, String> devRealNames = Map.of(
                "dev02", "沈若彤", "dev03", "韩启明", "dev04", "陈子墨", "dev05", "苏晓岚",
                "dev06", "罗劲松", "dev07", "江远洲", "dev08", "顾天行");
        for (Map.Entry<String, String> e : devRealNames.entrySet()) {
            verifyRealname(uid.get(e.getKey()), e.getValue());
        }

        // ---------- 5. 成长值铺级（实名各已 +200，再补足到目标等级阈值之上） ----------
        // 阈值 {0,500,1000,2000,5000,10000} → dev01 Lv1 / dev02 Lv2 / dev03 Lv3 /
        // dev04、dev05 Lv4 / dev06、dev07 Lv5 / dev08 Lv6
        growthService.award(uid.get("dev02"), 400);   // 600  → Lv2
        growthService.award(uid.get("dev03"), 800);   // 1000 → Lv3
        growthService.award(uid.get("dev04"), 2300);  // 2500 → Lv4
        growthService.award(uid.get("dev05"), 2800);  // 3000 → Lv4
        growthService.award(uid.get("dev06"), 5800);  // 6000 → Lv5
        growthService.award(uid.get("dev07"), 8800);  // 9000 → Lv5
        growthService.award(uid.get("dev08"), 11800); // 12000→ Lv6

        // ---------- 6. 预充值（§8 ×10 后语义=资源点；§11.4 点数只能随充值订单确认到账） ----------
        // client01 的 500000 点全部经「管理员审核通过的 PAID 订单」入账：
        // 订单-账本（RECHARGE/IN，remark=ADMIN:WECHAT_QR:<单号>）-余额三者自洽。
        RechargeOrder paidOrder = rechargeOrderService.create(uid.get("client01"), new BigDecimal("500000"));
        rechargeOrderService.approveByAdmin(paidOrder.getId());
        log.info("[DataSeeder] PAID 充值订单 {}: points={} 汇率={} 折合 {} 元（client01 全额入账通道）",
                paidOrder.getOrderNo(), paidOrder.getPoints(), paidOrder.getExchangeRate(), paidOrder.getAmountCny());
        // 其余客户/开发者为演示历史流水，直接走充值入账原语（remark 标 SEED 通道，不与订单挂钩）
        walletService.recharge(uid.get("client02"), new BigDecimal("300000"), "SEED:RECHARGE:WECHAT");
        walletService.recharge(uid.get("client03"), new BigDecimal("200000"), "SEED:RECHARGE:BANK");
        walletService.recharge(uid.get("client04"), new BigDecimal("600000"), "SEED:RECHARGE:ALIPAY");
        walletService.recharge(uid.get("client05"), new BigDecimal("400000"), "SEED:RECHARGE:ALIPAY");
        // 开发者小额预充值（dev05/dev06 稍后申请提现，须有可提现余额；账本同样自洽）
        walletService.recharge(uid.get("dev05"), new BigDecimal("10000"), "SEED:RECHARGE:ALIPAY");
        walletService.recharge(uid.get("dev06"), new BigDecimal("20000"), "SEED:RECHARGE:ALIPAY");
        // §11.7 演示订单三态补全：client02 一笔 PENDING（只落单、钱包不动）、client03 一笔 REJECTED（管理员驳回留痕）
        RechargeOrder pendingOrder = rechargeOrderService.create(uid.get("client02"), new BigDecimal("10000"));
        log.info("[DataSeeder] PENDING 充值订单 {}: points={} amountCny={}（钱包未动，账本无此单）",
                pendingOrder.getOrderNo(), pendingOrder.getPoints(), pendingOrder.getAmountCny());
        RechargeOrder rejectedOrder = rechargeOrderService.create(uid.get("client03"), new BigDecimal("5000"));
        rechargeOrderService.rejectByAdmin(rejectedOrder.getId(), "转账截图金额与订单不一致，请核对收款码后重新提交");
        log.info("[DataSeeder] REJECTED 充值订单 {}: points={}（已驳回，不动账）",
                rejectedOrder.getOrderNo(), rejectedOrder.getPoints());

        // ---------- 7. 十二个需求 ----------
        // 7a. autoReview=false 阶段：R1~R4 发布后均为 PENDING_REVIEW
        Long r1 = publishAs(uid.get("client01"), "企业官网重构与 SEO 优化", RequirementCategory.WEB,
                List.of("Vue", "SEO"), "200000", "350000", 30,
                "公司官网老旧，需整体重构前端并做搜索引擎优化，要求给出关键词排名与收录量验收标准。");
        Long r2 = publishAs(uid.get("client02"), "微信小程序会员积分系统", RequirementCategory.APP,
                List.of("小程序", "Java"), "300000", "500000", 45,
                "为连锁门店开发会员积分小程序，含积分获取/兑换、门店核销、后台报表，需支持十万级会员。");
        Long r3 = publishAs(uid.get("client02"), "数据可视化监控大屏", RequirementCategory.DATA,
                List.of("ECharts", "数据仓库"), "150000", "250000", 20,
                "生产数据接入后以大屏展示，要求自适应 4K、支持钻取与告警联动。");
        Long r4 = publishAs(uid.get("client03"), "品牌官网 UI/UX 全量设计", RequirementCategory.UI,
                List.of("Figma", "设计规范"), "80000", "150000", 15,
                "输出品牌官网全套高保真设计稿与设计规范文档，含暗色模式两版。");
        // 7b. 管理员审核：R1 驳回（REJECTED 1 条）、R2 通过（OPEN）；R3/R4 保持 PENDING_REVIEW（2 条）
        SecurityPrincipal admin = as("admin");
        adminService.rejectRequirement(r1, "缺少上线时间与量化验收标准，请补充关键词排名目标后重新提交", admin);
        adminService.approveRequirement(r2, admin);
        unbind();
        // 7c. 打开免审开关，R5~R12 发布即 OPEN
        settingsService.put(PlatformSettingsService.KEY_AUTO_REVIEW, "true", "需求是否免人工审核直接上架");
        Long r5 = publishAs(uid.get("client01"), "遗留系统 API 微服务化改造", RequirementCategory.API,
                List.of("Spring Cloud", "Go"), "250000", "400000", 60,
                "单体订单系统按领域拆分为微服务，要求灰度迁移方案与压测报告。");
        Long r6 = publishAs(uid.get("client03"), "AI 智能客服对话机器人", RequirementCategory.AI,
                List.of("NLP", "Python"), "180000", "300000", 40,
                "基于开源大模型微调电商客服机器人，支持工单转人工与知识库自学习。");
        Long r7 = publishAs(uid.get("client01"), "跨境电商独立站全栈开发", RequirementCategory.WEB,
                List.of("Next.js", "支付网关"), "280000", "450000", 50,
                "建设面向东南亚的独立站，含多语言、本地支付与物流轨迹对接。");
        Long r8 = publishAs(uid.get("client02"), "医疗预约挂号 App 双端", RequirementCategory.APP,
                List.of("Flutter", "iOS", "Android"), "120000", "200000", 45,
                "对接三家医院号源池，实现分时段预约、就诊提醒与在线支付。");
        Long r9 = publishAs(uid.get("client03"), "生产环境运维监控体系搭建", RequirementCategory.OPS,
                List.of("K8s", "Prometheus"), "60000", "120000", 20,
                "为 60 节点 K8s 集群搭建指标采集、日志聚合与告警值班流程。");
        Long r10 = publishAs(uid.get("client04"), "BI 报表平台与数仓分层建设", RequirementCategory.DATA,
                List.of("Doris", "ETL"), "100000", "180000", 35,
                "搭建 ODS/DWD/ADS 三层数仓并输出经营分析看板 20 张。");
        Long r11 = publishAs(uid.get("client05"), "社区团购小程序交易链路", RequirementCategory.APP,
                List.of("小程序", "MySQL"), "80000", "120000", 30,
                "含拼团、秒杀、自提点核销与团长佣金结算，日活预估 2 万。");
        Long r12 = publishAs(uid.get("client04"), "内容推荐算法离线数据管道", RequirementCategory.AI,
                List.of("Spark", "特征工程"), "50000", "90000", 25,
                "构建用户行为特征离线管道，T+1 产出召回特征表供算法侧消费。");

        // ---------- 8. 二十份投标（一人一标；dev01 未实名不投标） ----------
        // R2：dev02/dev03/dev05/dev06/dev07 五份在标 + dev08 投标后撤回（WITHDRAWN 1）
        bidAs(uid.get("dev02"), r2, "420000", 40, "曾主导三家零售会员小程序上线，熟悉积分账务对账，可按周演示。", "https://portfolio.demo/d02");
        bidAs(uid.get("dev03"), r2, "380000", 50, "有医药与零售双行业会员系统经验，附核销并发压测案例。", "https://portfolio.demo/d03");
        bidAs(uid.get("dev05"), r2, "450000", 38, "团队配置含前端/后端/测试，提供 3 个月免费运维。", "https://portfolio.demo/d05");
        bidAs(uid.get("dev06"), r2, "410000", 45, "自研低代码会员中台可复用，交付周期有保障。", "https://portfolio.demo/d06");
        bidAs(uid.get("dev07"), r2, "470000", 35, "双端原生开发，支持门店 POS 直连方案。", "https://portfolio.demo/d07");
        Long dev08R2Proposal = bidAs(uid.get("dev08"), r2, "490000", 42, "全栈独立开发，含灰度发布与监控。", "https://portfolio.demo/d08");
        as("dev08");
        proposalService.withdraw(dev08R2Proposal); // 撤回 → WITHDRAWN
        unbind();
        // R5：4 份在标；R6：3 份在标（合计 SUBMITTED 12）
        bidAs(uid.get("dev02"), r5, "310000", 55, "熟悉 Spring Cloud 拆解与灰度双写，有金融级迁移经验。", "https://portfolio.demo/d02");
        bidAs(uid.get("dev04"), r5, "360000", 60, "提供领域建模工作坊，交付含全链路压测脚本。", "https://portfolio.demo/d04");
        bidAs(uid.get("dev06"), r5, "290000", 65, "运维视角切入，改造与监控一体化。", "https://portfolio.demo/d06");
        bidAs(uid.get("dev08"), r5, "385000", 52, "架构评审出身，承诺回滚预案与 SLA。", "https://portfolio.demo/d08");
        bidAs(uid.get("dev03"), r6, "220000", 38, "开源 LLM 微调落地过三个客服场景，可复用训练管线。", "https://portfolio.demo/d03");
        bidAs(uid.get("dev05"), r6, "260000", 42, "数据侧强，负责知识库与语料清洗。", "https://portfolio.demo/d05");
        bidAs(uid.get("dev07"), r6, "210000", 45, "端侧对话交互体验优化经验。", "https://portfolio.demo/d07");
        // R7~R12：各 1~2 份在标，将全部被选标（ACCEPTED 6；其中 R7 的 dev02 落标单被自动 REJECTED 1）
        Long p7dev08 = bidAs(uid.get("dev08"), r7, "300000", 48, "东南亚本地支付渠道资源齐全，案例站可提供。", "https://portfolio.demo/d08-full");
        bidAs(uid.get("dev02"), r7, "330000", 45, "前端体验派，承诺核心 Web 指标全绿。", "https://portfolio.demo/d02-shop");
        Long p8dev07 = bidAs(uid.get("dev07"), r8, "150000", 44, "医疗ISV 合作背景，号源对接经验。", "https://portfolio.demo/d07-med");
        Long p9dev06 = bidAs(uid.get("dev06"), r9, "80000", 18, "值班流程 SOP 化交付，附现网告警收敛数据。", "https://portfolio.demo/d06-ops");
        Long p10dev05 = bidAs(uid.get("dev05"), r10, "120000", 34, "Doris 落地过三套分层数仓。", "https://portfolio.demo/d05-bi");
        Long p11dev04 = bidAs(uid.get("dev04"), r11, "90000", 28, "拼团秒杀账务防超卖方案成熟。", "https://portfolio.demo/d04-group");
        Long p12dev03 = bidAs(uid.get("dev03"), r12, "60000", 22, "Spark 特征管道 T+1 稳定产出经验。", "https://portfolio.demo/d03-ml");

        // ---------- 9. 六个需求选标 → 生成 6 个项目（§5.4 抽成率快照随投标者等级折扣） ----------
        Long p1 = acceptAs(uid.get("client01"), p7dev08);  // 300000，client01，dev08 Lv6 → 保持 PENDING_FUNDING
        Long p2 = acceptAs(uid.get("client02"), p8dev07);  // 150000，client02，dev07 Lv5
        Long p3 = acceptAs(uid.get("client03"), p9dev06);  // 80000， client03，dev06 Lv5
        Long p4 = acceptAs(uid.get("client04"), p10dev05); // 120000，client04，dev05 Lv4
        Long p5 = acceptAs(uid.get("client05"), p11dev04); // 90000， client05，dev04 Lv4 → 走完整验收线
        Long p6 = acceptAs(uid.get("client04"), p12dev03); // 60000， client04，dev03 Lv3 → 纠纷线
        log.info("[DataSeeder] 六个项目创建完成：P1={} P2={} P3={} P4={} P5={} P6={}", p1, p2, p3, p4, p5, p6);

        // ---------- 10. 项目全流程推进（覆盖 §8 五种项目状态） ----------
        // P1：不付款，保持 PENDING_FUNDING（1 条）
        // P2：托管付款 → IN_PROGRESS（1/2）
        fundAs(uid.get("client02"), p2);
        progressAs(uid.get("dev07"), p2, 35, "完成号源池对接与预约主流程原型，进入分时段排班开发。");
        // P3：托管付款 → IN_PROGRESS（2/2）
        fundAs(uid.get("client03"), p3);
        progressAs(uid.get("dev06"), p3, 60, "Prometheus+Alertmanager 已上线，正在收敛误报。");
        // P4：托管付款 → 交付 → DELIVERED（交付物 1）
        fundAs(uid.get("client04"), p4);
        progressAs(uid.get("dev05"), p4, 80, "ODS/DWD 分层建模完成，ADS 看板联调中。");
        deliverAs(uid.get("dev05"), p4, "第一批交付：数仓分层脚本 + 看板清单说明。", "/api/uploads/demo/bi-dwh-v1.zip");
        // P5：托管付款 → 交付 → 要求修改 → 再交付 → 验收（交付物 2、3；COMPLETED 1，需求转 COMPLETED）
        fundAs(uid.get("client05"), p5);
        progressAs(uid.get("dev04"), p5, 70, "拼团与秒杀链路完成，佣金结算对账开发中。");
        deliverAs(uid.get("dev04"), p5, "首轮交付：交易链路 + 核销模块。", "/api/uploads/demo/group-buy-v1.zip");
        revisionAs(uid.get("client05"), p5, "支付回调缺少幂等键，高峰期出现重复发货，请修复后重交。");
        progressAs(uid.get("dev04"), p5, 90, "已补回调幂等与对账补偿任务，回归测试通过。");
        deliverAs(uid.get("dev04"), p5, "二轮交付：幂等修复 + 佣金结算报表。", "/api/uploads/demo/group-buy-v2.zip");
        acceptProjectAs(uid.get("client05"), p5, "验收通过，交付质量符合预期。");
        // P6：托管付款 → 交付 → 发起纠纷 → DISPUTED（交付物 4）
        fundAs(uid.get("client04"), p6);
        progressAs(uid.get("dev03"), p6, 50, "行为日志清洗与特征宽表初版已产出。");
        deliverAs(uid.get("dev03"), p6, "首轮交付：Spark 管道源码与调度说明。", "/api/uploads/demo/rec-pipeline-v1.zip");
        SecurityPrincipal dev03 = as("dev03");
        disputeService.create(p6, new ProjectDtos.CreateDisputeRequest(
                "需求范围分歧",
                "客户在验收时追加了实时特征要求，超出原始离线管道范围，希望平台裁定范围与补偿。",
                new BigDecimal("20000.00")), dev03);
        unbind();

        // ---------- 11. 双向互评（仅 COMPLETED 项目可评；每方向一次，重复将 5005） ----------
        SecurityPrincipal client05 = as("client05");
        reviewService.review(p5, new ProjectDtos.ReviewRequest(
                5, 5, 5, 4, List.of("代码规范", "响应及时"),
                "两轮交付都按期，修改意见当天响应，佣金对账报表很实用。"), client05);
        unbind();
        SecurityPrincipal dev04 = as("dev04");
        reviewService.review(p5, new ProjectDtos.ReviewRequest(
                5, 5, 4, 5, List.of("需求清晰", "付款爽快"),
                "客户方对接人专业，验收标准明确，托管付款后沟通效率很高。"), dev04);
        unbind();

        // ---------- 12. 提现单三态（§5.6 申请即冻结 → 审核出金 / 驳回退回；§11.4 金额=资源点，单存汇率快照） ----------
        WithdrawalRequest w1 = walletService.applyWithdraw(uid.get("dev04"), new WalletDtos.WithdrawRequest(
                new BigDecimal("50000"), WithdrawMethod.ALIPAY, "chenzimo@example.alipay", "陈子墨"));
        walletService.approveWithdraw(w1.getId(), adminId, "沙箱打款成功（T+0 模拟）");
        WithdrawalRequest w2 = walletService.applyWithdraw(uid.get("dev05"), new WalletDtos.WithdrawRequest(
                new BigDecimal("3000"), WithdrawMethod.WECHAT, "suxiaolan-wx", "苏晓岚"));
        walletService.rejectWithdraw(w2.getId(), adminId, "收款账户与实名信息不一致，请修改后重新申请");
        walletService.applyWithdraw(uid.get("dev06"), new WalletDtos.WithdrawRequest(
                new BigDecimal("8000"), WithdrawMethod.BANK, "6222 0202 0011 2233 44", "罗劲松")); // 保持 PENDING

        // ---------- 13. 会话与消息（3 会话 × 6 消息 = 18） ----------
        // C1：P5 项目会话（client05 ↔ dev04）
        SecurityPrincipal c5 = as("client05");
        Long conv1 = chatService.open(new ChatDtos.OpenConversationRequest(ConversationType.PROJECT, p5, null), c5).id();
        unbind();
        chatSend("client05", conv1, "项目已验收，佣金结算这块后面有迭代需求再找你。");
        chatSend("dev04", conv1, "好的，对账任务我留了扩展文档，随时可接。");
        chatSend("client05", conv1, "二期大概下个月启动，预算我会走公司审批。");
        chatSend("dev04", conv1, "收到，先把接口文档同步到仓库了。");
        chatSend("client05", conv1, "感谢，验收单我打了五星。");
        chatSend("dev04", conv1, "合作愉快！");
        // C2：P2 项目会话（dev07 ↔ client02）
        SecurityPrincipal d7 = as("dev07");
        Long conv2 = chatService.open(new ChatDtos.OpenConversationRequest(ConversationType.PROJECT, p2, null), d7).id();
        unbind();
        chatSend("dev07", conv2, "号源池接口联调排到周三，医院侧运维在吗？");
        chatSend("client02", conv2, "在的，他们的工程师周四全天在线。");
        chatSend("dev07", conv2, "好，那就周四上午十点开始。");
        chatSend("client02", conv2, "收到，我拉个三方群。");
        chatSend("dev07", conv2, "另外分时段粒度按 15 分钟可以吗？");
        chatSend("client02", conv2, "可以，就按 15 分钟。");
        // C3：R2 需求咨询会话（dev02 → client01？R2 作者是 client02；改用 R2 咨询 dev02 ↔ client02）
        SecurityPrincipal d2 = as("dev02");
        Long conv3 = chatService.open(new ChatDtos.OpenConversationRequest(ConversationType.REQUIREMENT, r2, null), d2).id();
        unbind();
        chatSend("dev02", conv3, "投标前咨询：会员数据要迁移吗？现有系统有历史积分。");
        chatSend("client02", conv3, "需要迁移约 12 万会员与两年积分流水。");
        chatSend("dev02", conv3, "了解，核销走小程序码还是 POS 反扫？");
        chatSend("client02", conv3, "两种都要，POS 走现有银网联通道。");
        chatSend("dev02", conv3, "明白，方案里已补充双通道核销设计。");
        chatSend("client02", conv3, "好的，评标时重点看这块。");

        // ---------- 14. 平台公告通知（若干） ----------
        for (String name : List.of("client01", "client02", "client03", "client04", "client05",
                "dev02", "dev03", "dev04", "dev05", "dev06", "dev07", "dev08")) {
            notificationService.notify(uid.get(name), NotificationType.SYSTEM,
                    "平台公告：托管资金安全升级",
                    "即日起托管放款增加双重校验，钱包流水可在「我的钱包」逐笔核对。", "/wallet");
        }
        // dev01 单独提示：完成实名才能投标（§5.5 门槛）
        notificationService.notify(uid.get("dev01"), NotificationType.ADMIN,
                "完成实名认证解锁投标", "投标前需实名，请前往「账号安全」提交认证材料。", "/settings/realname");

        // ---------- 15. 浏览量浏览若干（view_count 真实自增） ----------
        bumpViewCount(r2, "client03");
        bumpViewCount(r2, "dev02");
        bumpViewCount(r5, "dev08");
        bumpViewCount(r5, "client01");
        bumpViewCount(r6, "dev03");
        bumpViewCount(r6, "client02");
        bumpViewCount(r7, "dev04");
        bumpViewCount(r9, "client05");
        bumpViewCount(r11, "dev07");
        bumpViewCount(r12, "dev06");

        log.info("[DataSeeder] ===== 种子数据生成结束 =====");
    }

    // ==================================================================
    // 身份绑定（模拟 JwtAuthFilter 注入，角色以库内为准）
    // ==================================================================

    /** 将指定用户绑定为“当前登录人”，返回其 SecurityPrincipal（服务层只认这个身份） */
    private SecurityPrincipal as(String username) {
        User u = userRepository.findByUsername(username)
                .orElseThrow(() -> new BusinessException(ErrorCode.INTERNAL_ERROR, "种子账号缺失: " + username));
        List<Role> roles = userRoleRepository.findByUserId(u.getId()).stream()
                .map(UserRole::getRole).toList();
        List<SimpleGrantedAuthority> authorities = roles.stream()
                .map(r -> new SimpleGrantedAuthority("ROLE_" + r.name())).toList();
        SecurityPrincipal principal = new SecurityPrincipal(u.getId(), u.getUsername(), roles);
        SecurityContextHolder.getContext().setAuthentication(
                new UsernamePasswordAuthenticationToken(principal, null, authorities));
        return principal;
    }

    private void unbind() {
        SecurityContextHolder.clearContext();
    }

    // ==================================================================
    // 建号 / 通用小工具
    // ==================================================================

    private Long createAdmin(String username, String email, String nickname, String phone, String city) {
        User u = new User();
        u.setUsername(username);
        u.setEmail(email);
        u.setPasswordHash(passwordEncoder.encode("123456"));
        u.setNickname(nickname);
        u.setPhone(phone);
        u.setCity(city);
        u.setAccountStatus(AccountStatus.ACTIVE);
        u.setRealnameStatus(RealnameStatus.VERIFIED);
        u.assignRole(Role.ADMIN);
        User saved = userRepository.save(u);
        // 钱包与成长值与注册流程保持同源
        walletService.getOrCreate(saved.getId());
        growthService.getOrCreate(saved.getId());
        return saved.getId();
    }

    private Long registerClient(String username, String email, String nickname, String phone, String city) {
        return authService.register(new AuthDtos.RegisterRequest(username, email, "123456", nickname,
                List.of(Role.CLIENT), phone, null, city)).user().id();
    }

    private Long registerDev(String username, String email, String nickname, String phone, String city, List<String> skills) {
        return authService.register(new AuthDtos.RegisterRequest(username, email, "123456", nickname,
                List.of(Role.DEVELOPER), phone, skills, city)).user().id();
    }

    /** 实名两步：用户提交 → 管理员通过（+200 成长值由服务真实触发） */
    private void verifyRealname(Long userId, String realName) {
        // 18 位身份证样式测试号（15 位前缀 + 3 位派生），仅用于走通掩码与状态流转，服务不校验真实性
        String idNo = "110101199001011" + String.format("%03d", Math.abs(userId.intValue() * 7 + 13) % 1000);
        userService.submitRealname(userId, new UserDtos.RealnameRequest(realName, idNo));
        userService.approveRealname(userId);
    }

    /** 发布需求（绑定发布者身份，走真实状态机） */
    private Long publishAs(Long userId, String title, RequirementCategory category, List<String> tags,
                           String budgetMin, String budgetMax, int days, String description) {
        as(usernameOf(userId));
        Long id = requirementService.publish(new RequirementDtos.PublishRequirementRequest(
                title, description, category, tags,
                new BigDecimal(budgetMin), new BigDecimal(budgetMax), days,
                LocalDate.now().plusDays(days + 10))).id();
        unbind();
        return id;
    }

    /** 投标（绑定开发者身份；实名门槛/一人一标由服务强制） */
    private Long bidAs(Long devId, Long requirementId, String price, int deliveryDays, String cover, String portfolio) {
        as(usernameOf(devId));
        Long id = proposalService.bid(requirementId, new ProposalDtos.CreateProposalRequest(
                new BigDecimal(price), deliveryDays, cover, portfolio)).id();
        unbind();
        return id;
    }

    private Long acceptAs(Long clientId, Long proposalId) {
        as(usernameOf(clientId));
        Long id = proposalService.accept(proposalId).id();
        unbind();
        return id;
    }

    private void fundAs(Long clientId, Long projectId) {
        as(usernameOf(clientId));
        projectService.fund(projectId);
        unbind();
    }

    private void progressAs(Long devId, Long projectId, int progress, String note) {
        as(usernameOf(devId));
        projectService.updateProgress(projectId, new ProjectDtos.ProgressRequest(progress, note));
        unbind();
    }

    private void deliverAs(Long devId, Long projectId, String note, String fileUrl) {
        as(usernameOf(devId));
        projectService.submitDeliverable(projectId,
                new ProjectDtos.DeliverableRequest(note, List.of(fileUrl)));
        unbind();
    }

    private void revisionAs(Long clientId, Long projectId, String note) {
        as(usernameOf(clientId));
        projectService.requestRevision(projectId, new ProjectDtos.RevisionRequest(note));
        unbind();
    }

    private void acceptProjectAs(Long clientId, Long projectId, String note) {
        as(usernameOf(clientId));
        projectService.accept(projectId, new ProjectDtos.AcceptRequest(note));
        unbind();
    }

    private void chatSend(String username, Long conversationId, String content) {
        SecurityPrincipal me = as(username);
        chatService.send(conversationId, new ChatDtos.SendMessageRequest(content, null), me);
        unbind();
    }

    private void bumpViewCount(Long requirementId, String viewer) {
        as(viewer);
        requirementService.detail(requirementId);
        unbind();
    }

    private String usernameOf(Long userId) {
        return userRepository.findById(userId).map(User::getUsername)
                .orElseThrow(() -> new BusinessException(ErrorCode.INTERNAL_ERROR, "用户缺失 id=" + userId));
    }

    // ==================================================================
    // 自检日志（数量与状态分布，供启动报告核对）
    // ==================================================================

    private void selfCheck() {
        Map<String, Object> summary = new LinkedHashMap<>();
        summary.put("users", userRepository.count());
        summary.put("requirements", dist(requirementRepository.findAll(), Requirement::getStatus));
        summary.put("proposals", dist(proposalRepository.findAll(), Proposal::getStatus));
        summary.put("projects", dist(projectRepository.findAll(), Project::getStatus));
        summary.put("deliverables", deliverableRepository.count());
        summary.put("reviews", reviewRepository.count());
        summary.put("withdrawals", dist(withdrawRepository.findAll(), WithdrawalRequest::getStatus));
        summary.put("rechargeOrders", dist(rechargeOrderRepository.findAll(), RechargeOrder::getStatus));
        summary.put("disputes", com.itgig.domain.entity.Dispute.class.getName() + ":" + countDisputes());
        summary.put("conversations", conversationRepository.count());
        summary.put("messages", chatMessageRepository.count());
        summary.put("notifications", notificationRepository.count());
        summary.put("walletTxns", txnRepository.count());
        summary.put("settings", settingsService.view());
        log.info("[DataSeeder] 种子自检汇总: {}", summary);

        // 资金守恒抽检：每个钱包 balance/frozen 非负且与最近流水快照一致（record 原语已强制，此处仅日志）
        walletRepository.findAll().forEach(w -> {
            if (w.getBalance().signum() < 0 || w.getFrozenAmount().signum() < 0) {
                log.error("[DataSeeder] 资金不变量被破坏: userId={} balance={} frozen={}",
                        w.getUserId(), w.getBalance(), w.getFrozenAmount());
            }
        });
        txnRepository.findAll().stream().collect(Collectors.groupingBy(
                WalletTransaction::getUserId, LinkedHashMap::new, Collectors.counting()))
                .forEach((u, c) -> log.debug("[DataSeeder] 用户 {} 账本流水 {} 条", u, c));
    }

    private long countDisputes() {
        // 纠纷计数走仓储（避免额外注入字段膨胀，直接按项目状态推算亦可）
        return projectRepository.findAll().stream()
                .filter(p -> p.getStatus() == com.itgig.domain.enums.ProjectStatus.DISPUTED).count();
    }

    private <E, K> Map<K, Long> dist(List<E> list, Function<E, K> keyFn) {
        return list.stream().collect(Collectors.groupingBy(keyFn, LinkedHashMap::new, Collectors.counting()));
    }
}

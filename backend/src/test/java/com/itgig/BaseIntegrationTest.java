package com.itgig;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.itgig.domain.entity.User;
import com.itgig.domain.enums.AccountStatus;
import com.itgig.domain.enums.RealnameStatus;
import com.itgig.domain.enums.RequirementCategory;
import com.itgig.domain.enums.Role;
import com.itgig.dto.AuthDtos.LoginRequest;
import com.itgig.dto.AuthDtos.RegisterRequest;
import com.itgig.dto.ProjectDtos.AcceptRequest;
import com.itgig.dto.ProjectDtos.CancelProjectRequest;
import com.itgig.dto.ProjectDtos.DeliverableRequest;
import com.itgig.dto.ProjectDtos.ProgressRequest;
import com.itgig.dto.ProjectDtos.ProjectView;
import com.itgig.dto.ProjectDtos.RevisionRequest;
import com.itgig.dto.ProposalDtos.CreateProposalRequest;
import com.itgig.dto.ProposalDtos.ProposalView;
import com.itgig.dto.RequirementDtos.PublishRequirementRequest;
import com.itgig.dto.RequirementDtos.RequirementView;
import com.itgig.dto.UserDtos.RealnameRequest;
import com.itgig.init.DataSeeder;
import com.itgig.repository.UserRepository;
import com.itgig.repository.WalletRepository;
import com.itgig.repository.WalletTransactionRepository;
import com.itgig.security.SecurityPrincipal;
import com.itgig.service.AuthService;
import com.itgig.service.ChatService;
import com.itgig.service.GrowthService;
import com.itgig.service.PlatformSettingsService;
import com.itgig.service.ProjectService;
import com.itgig.service.ProposalService;
import com.itgig.service.RequirementService;
import com.itgig.service.ReviewService;
import com.itgig.service.UserService;
import com.itgig.service.WalletService;
import org.junit.jupiter.api.BeforeEach;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.web.servlet.MockMvc;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.concurrent.atomic.AtomicLong;

/**
 * SPEC §9 集成测试基座。
 * 设计要点：
 * 1) 独立内存库（MODE=MySQL + create-drop），绝不触碰文件库 ./data/itgig；
 * 2) @MockBean 屏蔽 §8 种子数据器，测试数据完全由用例自造，结果确定；
 *    种子缺省下平台参数走兜底值：feeRate=0.10、autoReview=true、withdrawMin=1000（资源点）、
 *    withdrawFee=0.01、exchangeRate=10（§11.2 兜底）、rechargeMin=100、sandboxAutoConfirm=true；
 * 3) 身份注入与 DataSeeder 同款：SecurityContext 中放 SecurityPrincipal，
 *    服务层一律通过 CurrentUser.require() 取身份（身份绝不来自 userId 参数）；
 * 4) 平台系统账号 platform 与管理员 admin 直接建库注册（authService 拒绝注册 ADMIN 角色），
 *    钱包/成长值经服务初始化，保证 §5.2 平台抽成记账有账可落。
 */
@SpringBootTest(properties = {
        "spring.datasource.url=jdbc:h2:mem:itgig_test;MODE=MySQL;DB_CLOSE_DELAY=-1;DB_CLOSE_ON_EXIT=FALSE",
        "spring.datasource.driver-class-name=org.h2.Driver",
        "spring.datasource.username=sa",
        "spring.datasource.password=",
        "spring.jpa.hibernate.ddl-auto=create-drop",
        "spring.jpa.open-in-view=false",
        // §5.2 超时自动验收定时任务：测试中绝不自动跑，改由用例显式调用 projectService.autoAcceptExpired()
        "app.escrow.scheduling-enabled=false",
        "logging.level.root=WARN"
})
@AutoConfigureMockMvc
public abstract class BaseIntegrationTest {

    protected static final String PASSWORD = "123456";
    protected static final String ADMIN_USERNAME = "admin";

    /** 屏蔽 §8 种子数据器：测试库必须从干净状态开始 */
    @MockBean
    protected DataSeeder seeder;

    @Autowired protected MockMvc mockMvc;
    @Autowired protected ObjectMapper objectMapper;
    @Autowired protected PasswordEncoder passwordEncoder;

    @Autowired protected AuthService authService;
    @Autowired protected UserService userService;
    @Autowired protected RequirementService requirementService;
    @Autowired protected ProposalService proposalService;
    @Autowired protected ProjectService projectService;
    @Autowired protected WalletService walletService;
    @Autowired protected ReviewService reviewService;
    @Autowired protected ChatService chatService;
    @Autowired protected GrowthService growthService;
    @Autowired protected PlatformSettingsService settingsService;

    @Autowired protected UserRepository userRepository;
    @Autowired protected WalletRepository walletRepository;
    @Autowired protected WalletTransactionRepository txnRepository;

    /** 全局自增：多套件共享同一缓存上下文与内存库，用户名必须全 JVM 唯一 */
    private static final AtomicLong GLOBAL_SEQ = new AtomicLong();
    private static final long RUN_TAG = System.currentTimeMillis() % 100000000L;

    @BeforeEach
    void bootstrapSystemAccounts() {
        ensureSystemAccounts();
    }

    protected String username() {
        return "t_u" + RUN_TAG + "_" + GLOBAL_SEQ.incrementAndGet();
    }

    // ------------------------------------------------------------------
    // 系统账号（platform 记账主体 + admin 管理员）
    // ------------------------------------------------------------------

    private void ensureSystemAccounts() {
        if (userRepository.findByUsername("platform").isEmpty()) {
            User p = createSystemUser("platform", "platform@itgig.local");
            // platform 系统钱包：§5.2 平台抽成 PLATFORM_FEE 账本的记账主体
            walletService.getOrCreate(p.getId());
            growthService.getOrCreate(p.getId());
        }
        if (userRepository.findByUsername(ADMIN_USERNAME).isEmpty()) {
            User a = createSystemUser(ADMIN_USERNAME, "admin@itgig.local");
            walletService.getOrCreate(a.getId());
            growthService.getOrCreate(a.getId());
        }
    }

    private User createSystemUser(String name, String email) {
        User u = new User();
        u.setUsername(name);
        u.setEmail(email);
        u.setPasswordHash(passwordEncoder.encode(PASSWORD));
        u.setNickname(name);
        u.setAccountStatus(AccountStatus.ACTIVE);
        u.setRealnameStatus(RealnameStatus.VERIFIED);
        u.assignRole(Role.ADMIN);
        return userRepository.save(u);
    }

    // ------------------------------------------------------------------
    // 身份绑定：与 DataSeeder 同款 SecurityContext 注入
    // 角色一律经 rolesOf（仓储查询）读取，避免游离态懒加载异常
    // ------------------------------------------------------------------

    protected void as(String username) {
        User u = userRepository.findByUsername(username).orElseThrow();
        List<Role> roles = userService.rolesOf(u.getId());
        List<SimpleGrantedAuthority> authorities = roles.stream()
                .map(r -> new SimpleGrantedAuthority("ROLE_" + r.name()))
                .toList();
        SecurityPrincipal principal = new SecurityPrincipal(u.getId(), u.getUsername(), roles);
        SecurityContextHolder.getContext().setAuthentication(
                new UsernamePasswordAuthenticationToken(principal, null, authorities));
    }

    protected void unbind() {
        SecurityContextHolder.clearContext();
    }

    protected SecurityPrincipal principal(String username) {
        User u = userRepository.findByUsername(username).orElseThrow();
        return new SecurityPrincipal(u.getId(), u.getUsername(), userService.rolesOf(u.getId()));
    }

    // ------------------------------------------------------------------
    // 业务夹具
    // ------------------------------------------------------------------

    /** 走正式注册链路（同事务初始化 wallet + user_growth） */
    protected Long register(String username, List<Role> roles) {
        return authService.register(new RegisterRequest(
                username, username + "@test.local", PASSWORD,
                "测试用户" + username, roles, null, List.of("Java"), "杭州")).user().id();
    }

    /** 实名两步：提交 + 管理员通过（与 §6.10 审核链路等价的服务层调用） */
    protected void verifyRealname(Long userId) {
        String idNo = "110101199001011" + String.format("%03d", Math.abs(userId * 7 + 13) % 1000);
        userService.submitRealname(userId, new RealnameRequest("测试实名", idNo));
        userService.approveRealname(userId);
    }

    protected String loginToken(String username) {
        return authService.login(new LoginRequest(username, PASSWORD)).accessToken();
    }

    protected Long userId(String username) {
        return userRepository.findByUsername(username).orElseThrow().getId();
    }

    protected Long adminId() {
        return userId(ADMIN_USERNAME);
    }

    /** 发布需求：autoReview 兜底为 true → 直接 OPEN */
    protected Long publish(String clientUsername, String title, String price) {
        as(clientUsername);
        try {
            RequirementView v = requirementService.publish(new PublishRequirementRequest(
                    title,
                    "这是一个用于自动化测试的需求：需要交付一个完整的后台管理系统，包含用户、权限与报表模块。",
                    RequirementCategory.WEB,
                    List.of("Java", "SpringBoot", "Vue"),
                    new BigDecimal(price), new BigDecimal(price).add(new BigDecimal("1000")),
                    14, LocalDate.now().plusDays(30)));
            return v.id();
        } finally {
            unbind();
        }
    }

    /** 开发者投标（要求调用前已完成实名） */
    protected ProposalView bid(Long requirementId, String devUsername, String price) {
        as(devUsername);
        try {
            return proposalService.bid(requirementId, new CreateProposalRequest(
                    new BigDecimal(price), 14, "我有同类项目经验，可按期交付，附作品集链接。", null));
        } finally {
            unbind();
        }
    }

    /** 选标 → 生成 PENDING_FUNDING 项目（§5.5：其余投标自动 REJECTED） */
    protected ProjectView accept(Long proposalId, String clientUsername) {
        as(clientUsername);
        try {
            return proposalService.accept(proposalId);
        } finally {
            unbind();
        }
    }

    /** 底层充值（测试夹具直接入账，模拟资金已进池）+ 托管付款（§5.2 冻结） */
    protected ProjectView fund(String clientUsername, Long projectId, String escrow) {
        walletService.recharge(userId(clientUsername), new BigDecimal(escrow).add(new BigDecimal("10000")),
                "TEST:RECHARGE");
        as(clientUsername);
        try {
            return projectService.fund(projectId);
        } finally {
            unbind();
        }
    }

    /**
     * 完整成交链路夹具：客户 + 实名开发者 + 需求 + 投标 + 选标 + 充值托管。
     * 返回 IN_PROGRESS 项目视图（托管金额 = 投标价），并记录 Funding 上下文。
     */
    protected ProjectView fundedProject(String price) {
        String c = username();
        String d = username();
        register(c, List.of(Role.CLIENT));
        Long devId = register(d, List.of(Role.DEVELOPER));
        verifyRealname(devId);
        Long rid = publish(c, "测试需求-" + c, price);
        ProposalView p = bid(rid, d, price);
        ProjectView project = accept(p.id(), c);
        ProjectView funded = fund(c, project.id(), price);
        LAST_FUNDING.set(new Funding(c, d, rid, p.id(), funded.id()));
        return funded;
    }

    /** fundedProject 的上下文（避免每个用例重复拼装参数） */
    protected record Funding(String client, String developer, Long requirementId,
                             Long proposalId, Long projectId) {}

    private static final ThreadLocal<Funding> LAST_FUNDING = new ThreadLocal<>();

    protected Funding lastFunding() {
        return LAST_FUNDING.get();
    }

    /** 交付并验收：IN_PROGRESS → DELIVERED → COMPLETED（含结算放款） */
    protected ProjectView deliverAndAccept(Funding f) {
        as(f.developer());
        try {
            projectService.updateProgress(f.projectId(), new ProgressRequest(60, "完成核心开发与自测"));
            projectService.submitDeliverable(f.projectId(),
                    new DeliverableRequest("第一轮交付：源码与部署文档", List.of("/api/uploads/deliver-v1.zip")));
        } finally {
            unbind();
        }
        as(f.client());
        try {
            return projectService.accept(f.projectId(), new AcceptRequest("功能齐全，验收通过"));
        } finally {
            unbind();
        }
    }

    /** 要求修改 + 二轮交付：DELIVERED → REVISION → DELIVERED */
    protected void reviseOnce(Funding f) {
        as(f.client());
        try {
            projectService.requestRevision(f.projectId(), new RevisionRequest("导出按钮样式需要调整"));
        } finally {
            unbind();
        }
        as(f.developer());
        try {
            projectService.submitDeliverable(f.projectId(),
                    new DeliverableRequest("第二轮交付：按意见修改", List.of("/api/uploads/deliver-v2.zip")));
        } finally {
            unbind();
        }
    }

    /** 客户取消项目（已托管则 §5.2 全额退款） */
    protected ProjectView cancelProject(Funding f, String reason) {
        as(f.client());
        try {
            return projectService.cancel(f.projectId(), new CancelProjectRequest(reason));
        } finally {
            unbind();
        }
    }
}

# junit-demo · Spring Boot 3.5 + JUnit 5 全特性示例工程

一个**可真实 `mvn test` 跑通**的示例工程，用最小业务代码把 JUnit Jupiter 与 Spring Boot Test 的几乎全部用法跑给你看。零自定义框架、零 JUnit 4、零数据库安装（H2 内存库）。

## 一键运行

```bash
cd junit-demo
mvn -B test 2>&1 | tee verify.log
echo "MVN_EXIT=${PIPESTATUS[0]}"
```

期望结尾：

```
[INFO] Results:
[WARNING] Tests run: 142, Failures: 0, Errors: 0, Skipped: 1
[INFO] BUILD SUCCESS
```

`Skipped: 1` 是 `LifecycleTest.intentionallyDisabled()` 故意演示 `@Disabled`，不是失败。

全部命令（环境自检、依赖树、单类/单方法、按 Tag、Surefire 报告、逐用例计数复核、清理复现）见博客**第 18 节「完整命令清单」**。

## 环境矩阵（实测）

| 项 | 值 |
| --- | --- |
| JDK | 21.0.2（`JAVA_HOME=D:\Programs\Java\jdk-21`） |
| Maven | 3.6.3（本机 `D:\Programs\apache-maven-3.6.3\bin\mvn.cmd`；本地仓库 `D:\maven\repo`） |
| Spring Boot | 3.5.16（Spring Framework 6.2.19） |
| JUnit | Jupiter 5.12.2 / Platform 1.12.2 |
| Mockito | 5.17.0 |
| 其他 | AssertJ 3.27.7、H2 2.3.232、Hibernate 6.6.53、Surefire 3.5.4 |

依赖版本全部由 `spring-boot-starter-parent:3.5.16` 的 BOM 管理；只有 `junit-platform-suite-engine` 需要显式声明版本（`starter-test` 不包含它）。首次构建需能访问 Maven Central。

## 目录结构

```text
junit-demo/
├── pom.xml
├── README.md
└── src/
    ├── main/
    │   ├── java/com/example/junit/
    │   │   ├── JunitDemoApplication.java      # @SpringBootApplication + Clock @Bean
    │   │   ├── basic/     Calculator, TextTools          # 纯计算，断言/参数化用
    │   │   ├── domain/    User                          # JPA @Entity
    │   │   ├── repo/      UserRepository                # 派生查询 + @Query
    │   │   ├── service/   UserService, UserNotFoundException
    │   │   ├── web/       UserController, ApiExceptionHandler, UserDto,
    │   │   │             CreateUserRequest, ApiError
    │   │   └── client/    QuoteClient                   # RestTemplate 出站调用
    │   └── resources/application.yml
    └── test/
        ├── java/com/example/junit/
        │   ├── jupiter/        # 纯 JUnit Jupiter（9 个测试类 + 1 个扩展）
        │   │   ├── LifecycleTest.java
        │   │   ├── AssertionsTest.java
        │   │   ├── AssumptionsTest.java
        │   │   ├── ParameterizedSourcesTest.java
        │   │   ├── DynamicRepeatTimeoutTest.java
        │   │   ├── ConditionalTest.java
        │   │   ├── ExtensionShowcaseTest.java
        │   │   ├── TemplateAndParallelTest.java
        │   │   ├── SuiteDemoTest.java
        │   │   └── support/TraceExtension.java
        │   ├── mockito/       MockitoShowcaseTest.java
        │   ├── springboot/    # Spring Boot 测试切片与集成（9 个测试类）
        │   │   ├── SpringBootContextTest.java
        │   │   ├── ContextLifecycleTest.java
        │   │   ├── ApplicationEventsTest.java
        │   │   ├── OutputCaptureTest.java
        │   │   ├── WebMvcSliceTest.java
        │   │   ├── DataJpaSliceTest.java
        │   │   ├── JdbcSliceTest.java
        │   │   ├── JsonSliceTest.java
        │   │   ├── RestClientSliceTest.java
        │   │   └── HttpIntegrationTest.java
        │   └── suiteonly/     SuiteAlphaTest, SuiteBetaTest   # 仅由 @Suite 聚合演示
        └── resources/
            ├── junit-platform.properties   # 全局并行默认关闭（原因见下）
            ├── application-test.yml        # @ActiveProfiles("test")
            ├── users.csv                   # @CsvFileSource
            └── sql/users.sql               # @Sql
```

## 覆盖清单

| 主题 | 对应测试类 | 用例数 |
| --- | --- | --- |
| 生命周期 / `@Nested` / `@TestMethodOrder` / `TestInfo` / `@TempDir` / `@Disabled` | `LifecycleTest` | 6（1 skipped） |
| 断言全族 / `assertAll` / `assertThrows` / `assertTimeout*` / AssertJ | `AssertionsTest` | 7 |
| 假设 `assumeTrue` / `assumingThat` | `AssumptionsTest` | 3 |
| 全部参数化 Source + 转换 + 聚合 + 命名模板 | `ParameterizedSourcesTest` | 56 |
| `@TestFactory` / `@RepeatedTest` / `@Timeout` / `@TempDir` | `DynamicRepeatTimeoutTest` | 16 |
| 9 种条件执行注解 | `ConditionalTest` | 9 |
| 扩展模型 7 接口 + `@RegisterExtension` + 组合注解 | `ExtensionShowcaseTest` | 5 |
| `@TestTemplate` / `@Execution` / `@ResourceLock` | `TemplateAndParallelTest` | 6 |
| `@Suite` + `@SelectClasses` | `SuiteDemoTest` | 2 |
| Mockito 全套 + BDD + 严格 stub | `MockitoShowcaseTest` | 5 |
| `@SpringBootTest` 全参数 / 属性优先级 / `@MockitoBean` | `SpringBootContextTest` | 4 |
| `webEnvironment=NONE` / `@DirtiesContext` | `ContextLifecycleTest` | 3 |
| `@RecordApplicationEvents` | `ApplicationEventsTest` | 1 |
| `OutputCaptureExtension` | `OutputCaptureTest` | 2 |
| `@WebMvcTest` + `MockMvc` + `jsonPath` | `WebMvcSliceTest` | 4 |
| `@DataJpaTest` + `TestEntityManager` + `@Sql` + 事务回滚 | `DataJpaSliceTest` | 4 |
| `@JdbcTest` | `JdbcSliceTest` | 1 |
| `@JsonTest` + `JacksonTester` | `JsonSliceTest` | 3 |
| `@RestClientTest` + `MockRestServiceServer` | `RestClientSliceTest` | 1 |
| `RANDOM_PORT` + `TestRestTemplate` 真实 HTTP | `HttpIntegrationTest` | 2 |
| Suite 聚合的两个独立类 | `SuiteAlphaTest` / `SuiteBetaTest` | 2 |
| **合计** | **22 个报告类** | **142** |

## 三个必须知道的注意点

1. **全局并行默认关闭**。`src/test/resources/junit-platform.properties` 里 `junit.jupiter.execution.parallel.enabled=false`。Spring TestContext 会缓存并**共享** `ApplicationContext`，一旦全局并行，`@MockitoBean`、`@Sql`、`@DirtiesContext`、`@RecordApplicationEvents` 会互相踩踏。`TemplateAndParallelTest` 里的 `@Execution(CONCURRENT)` / `@ResourceLock` 是写法演示，在开关打开前不生效；博客第 9 章给出开启步骤与必须加的锁。
2. **`@Suite` 与 Surefire 会重复执行被选中的类**。本工程实测 `SuiteAlphaTest`/`SuiteBetaTest` 各跑两次（Surefire 直接发现一次 + Suite 引擎内一次）。生产项目用 `@SelectPackages` + Surefire `<excludes>`，或把 suite 放到独立模块。
3. **Surefire 3.5.4 对含 `@Nested` 的容器类，XML 头会写 `tests="0"`**，但 `<testcase>` 元素齐全。判断真实执行数请数 `<testcase>` 或用 `Tests run:` 汇总，不要只看 `tests=` 属性（博客第 19 章有复核脚本）。

## 已知简化（避免把示例当生产结论）

- `@DataJpaTest` 用 H2 内存库 + `ddl-auto=create-drop`，不验证真实数据库方言、索引与迁移脚本。
- `@RestClientTest` 用 `MockRestServiceServer` 拦截出站 HTTP，不验证超时、重试、连接池与 TLS。
- `QuoteClient` 用 `RestTemplate`；Boot 3.5 也支持 `RestClient` / `RestClient.Builder` 的同类拦截。
- 示例未引入 Testcontainers、JaCoCo、Failsafe、Pitest；博客第 15–16 章给出接入方式与取舍，但不假装它们已在本工程运行。
- 业务代码故意保持很小，重点是把测试 API 跑通，不示范领域建模。

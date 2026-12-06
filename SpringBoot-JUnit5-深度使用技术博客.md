# 基于 Spring Boot 的 JUnit 5 深度使用指南：从引擎原理到测试切片

> 这不是一份「@Test / @BeforeEach 速查小抄」。本文从 JUnit Platform 的发现与执行模型讲起，一路走到 Spring TestContext 的上下文缓存、Bean 覆盖与 10 余种测试切片，并把**每一个结论都落在一个真实编译运行通过的工程里**。
>
> 文中所有代码与命令均在 **JDK 21.0.2 + Maven 3.6.3 + Spring Boot 3.5.16 + JUnit Jupiter 5.12.2** 上真实执行过：本地 Windows 11 `mvn -B test` 得到 `Tests run: 142, Failures: 0, Errors: 0, Skipped: 1`（唯一 skipped 是故意演示 `@Disabled` 的用例），`BUILD SUCCESS`。全部参数用 `javap` 对 5.12.2 / 6.2.19 的 class 文件核对过，不靠记忆写默认值。
>
> 完整可运行工程见 `junit-demo/`，原始输出见 `docs/verification/`。

---

## 目录

| 章 | 内容 |
| --- | --- |
| 1 | 版本矩阵与依赖：先把地基打对 |
| 2 | JUnit 5 架构：一次 `mvn test` 到底发生了什么 |
| 3 | 生命周期、实例模型与嵌套测试 |
| 4 | 断言与假设：失败、中止、超时三种语义 |
| 5 | 参数化测试：把数据从代码里拆出来 |
| 6 | 动态测试、重复测试、超时、临时目录 |
| 7 | 条件执行：让测试自己决定跑不跑 |
| 8 | 扩展模型：JUnit 真正的扩展点 |
| 9 | 测试模板、并行执行与 Suite |
| 10 | Mockito 与 JUnit 的集成 |
| 11 | Spring TestContext 框架原理 |
| 12 | `@SpringBootTest` 全参数详解 |
| 13 | 测试切片矩阵：每一层只加载它需要的 Bean |
| 14 | Bean 覆盖、测试配置与属性优先级 |
| 15 | 数据层、事务与 Testcontainers |
| 16 | 工程实践、CI 与反模式 |
| 17 | **常用注解及参数速查表**（8 张大表） |
| 18 | **完整命令清单**（独立章节，逐条可复制） |
| 19 | 实测结果、证据与过程中修复的真实问题 |
| 20 | 常见坑与排错速查 |
| 附录 | 完整文件清单 / 版本兼容矩阵 |

---

## 1. 版本矩阵与依赖：先把地基打对

### 1.1 为什么版本必须成对出现

JUnit 5 不是一个 jar，而是**三层**：

- **JUnit Platform 1.12.2**：`junit-platform-commons`、`junit-platform-engine`、`junit-platform-launcher`、`junit-platform-suite-*`，负责发现与调度；
- **JUnit Jupiter 5.12.2**：`junit-jupiter-api`（写测试用的注解/断言）、`junit-jupiter-params`（参数化）、`junit-jupiter-engine`（执行 Jupiter 测试的引擎）；
- **JUnit Vintage**（本工程不用）：`junit-vintage-engine`，用来在 JUnit 5 平台上跑 JUnit 3/4 的测试。

Spring Boot 的 BOM 把前两层锁死成同一版本。`spring-boot-starter-test:3.5.16` 的实际依赖（读它的 POM 得到）是：

| 依赖 | 作用 |
| --- | --- |
| `spring-boot-starter` / `spring-boot-test` / `spring-boot-test-autoconfigure` | Spring TestContext、全部测试切片注解、MockMvc 自动配置 |
| `junit-jupiter` | Jupiter API + Params + Engine（**不含** Suite 引擎） |
| `mockito-core` / `mockito-junit-jupiter` | Mockito 本体 + `MockitoExtension` |
| `assertj-core` | 流式断言 |
| `hamcrest` / `jsonassert` / `json-path` / `xmlunit-core` / `awaitility` | 各种匹配器与异步等待 |
| `spring-test` / `spring-core` | `TestContext`、`MockMvc`、`MockRestServiceServer` |
| `jakarta.xml.bind-api` / `json-smart` | 传递依赖 |

**关键结论**：`@Suite` / `@SelectClasses` 在 `junit-platform-suite-engine` 里，而 `starter-test` **不带它**。想用 Suite 必须显式加依赖，且版本要与 Platform 对齐（这里 1.12.2）。

### 1.2 完整 `pom.xml`

```xml
<?xml version="1.0" encoding="UTF-8"?>
<project xmlns="http://maven.apache.org/POM/4.0.0"
         xmlns:xsi="http://www.w3.org/2001/XMLSchema-instance"
         xsi:schemaLocation="http://maven.apache.org/POM/4.0.0 https://maven.apache.org/xsd/maven-4.0.0.xsd">
    <modelVersion>4.0.0</modelVersion>

    <parent>
        <groupId>org.springframework.boot</groupId>
        <artifactId>spring-boot-starter-parent</artifactId>
        <version>3.5.16</version>
        <relativePath/>
    </parent>

    <groupId>com.example.junit</groupId>
    <artifactId>junit-demo</artifactId>
    <version>1.0.0</version>

    <properties>
        <java.version>21</java.version>
        <maven.compiler.release>21</maven.compiler.release>
        <project.build.sourceEncoding>UTF-8</project.build.sourceEncoding>
        <!-- JUnit Platform 1.12.2 matches Jupiter 5.12.2 managed by Boot 3.5.16 -->
        <junit-platform.version>1.12.2</junit-platform.version>
        <maven-surefire-plugin.version>3.5.4</maven-surefire-plugin.version>
    </properties>

    <dependencies>
        <dependency>
            <groupId>org.springframework.boot</groupId>
            <artifactId>spring-boot-starter-web</artifactId>
        </dependency>
        <dependency>
            <groupId>org.springframework.boot</groupId>
            <artifactId>spring-boot-starter-data-jpa</artifactId>
        </dependency>
        <dependency>
            <groupId>com.h2database</groupId>
            <artifactId>h2</artifactId>
            <scope>runtime</scope>
        </dependency>

        <dependency>
            <groupId>org.springframework.boot</groupId>
            <artifactId>spring-boot-starter-test</artifactId>
            <scope>test</scope>
        </dependency>
        <!-- @Suite lives here; spring-boot-starter-test does NOT bring it. -->
        <dependency>
            <groupId>org.junit.platform</groupId>
            <artifactId>junit-platform-suite-engine</artifactId>
            <version>${junit-platform.version}</version>
            <scope>test</scope>
        </dependency>
    </dependencies>

    <build>
        <plugins>
            <plugin>
                <groupId>org.apache.maven.plugins</groupId>
                <artifactId>maven-surefire-plugin</artifactId>
                <version>${maven-surefire-plugin.version}</version>
                <configuration>
                    <argLine>-Dfile.encoding=UTF-8</argLine>
                    <useModulePath>false</useModulePath>
                </configuration>
            </plugin>
        </plugins>
    </build>
</project>
```

几个容易踩的点：

1. **继承 `spring-boot-starter-parent` 而不是自己引 BOM**：它顺带把 `maven-compiler-plugin`（3.14.1）、`maven-surefire-plugin`（3.5.4）、`maven-resources-plugin` 版本和 `release=21` 都管好了。若项目已有自己的 parent，则改为 `dependencyManagement` 里 `import` `spring-boot-dependencies:3.5.16`，但要自己钉 Surefire 版本。
2. **Surefire ≥ 2.22.0** 才会自动探测 JUnit Platform provider；老版本会静默地「0 tests」。3.5.4 与 Platform 1.12.2 组合在本工程实测通过。
3. **不要同时引 `junit:junit:4` 和 `junit-vintage-engine`**，除非确实有遗留 JUnit 4 测试；混用会让 `@RunWith` 与 `@ExtendWith` 的语义在同一套报告里打架。
4. `useModulePath=false`：本工程没有 `module-info.java`，关掉 JPMS 可避免 `IllegalAccessError` 一类难以定位的问题。

### 1.3 `application.yml` 与测试配置

主配置只做一件事：给应用一个内存 H2，让 `@SpringBootTest(RANDOM_PORT)` 也能完整启动，且 `@DataJpaTest` 有表可建。

```yaml
spring:
  application:
    name: junit-demo
  datasource:
    url: jdbc:h2:mem:junitdemo;DB_CLOSE_DELAY=-1;DB_CLOSE_ON_EXIT=FALSE
    driver-class-name: org.h2.Driver
    username: sa
    password: ""
  jpa:
    hibernate:
      ddl-auto: create-drop
    open-in-view: false
  sql:
    init:
      mode: never      # 不让 data.sql 自动跑；@Sql 由测试自己控制时机
quote:
  base-url: https://api.example.com
```

`src/test/resources/junit-platform.properties` 是**全局开关**，本工程刻意不开并行：

```properties
# Spring TestContext 会缓存并共享 ApplicationContext；全局并行会让
# @MockitoBean / @DirtiesContext / @Sql / @RecordApplicationEvents 互相踩踏。
junit.jupiter.execution.parallel.enabled=false
junit.jupiter.testinstance.lifecycle.default=per_method
```

第 9 章会给出打开它的完整参数表与必须加的锁。

---

## 2. JUnit 5 架构：一次 `mvn test` 到底发生了什么

理解架构的价值在于：遇到「测试没被发现」「扩展没生效」「报告数字对不上」时，你能定位到具体环节，而不是瞎改注解。

### 2.1 三层职责

```text
┌──────────────────────────────────────────────────────────────┐
│ Maven / Gradle / IDE  →  JUnit Platform Launcher (API)        │
│   LauncherDiscoveryRequest = selectors + filters + params     │
└───────────────────────────┬──────────────────────────────────┘
                            │ discover()
        ┌───────────────────┼───────────────────┐
        ▼                   ▼                   ▼
  jupiter-engine      suite-engine        vintage-engine(未启用)
        │                   │
        │ 每个引擎返回一棵 TestDescriptor 树（Engine → Class → Method
        │   → @TestFactory DynamicTest / @ParameterizedTest invocation
        │   / @RepeatedTest repetition / @TestTemplate invocation）
        └───────────────────┼───────────────────┘
                            │ execute(ExecutionRequest)
                            ▼
              EngineExecutionListener 事件流
              (started / skipped / aborted / failed / finished)
                            │
                            ▼
              Surefire JUnitPlatformProvider → XML/TXT 报告 → 控制台汇总
```

- `TestDescriptor` 是**发现阶段的产物**，是一棵树而不是列表。这解释了为什么 `@Nested`、`@TestFactory`、`@ParameterizedTest` 的 invocation 在报告里表现为「容器 + 子用例」。
- `ExtensionContext` 是**执行阶段**每个节点拿到的上下文，有父子层级；`Store` 里的数据随节点生命周期销毁，这也是扩展之间传值的正规通道（`ExtensionContext.Namespace` + `getStore`）。
- `ExecutionCondition`（所有 `@EnabledOnOs` 等条件注解的背后）在**发现之后、实例化之前**求值，不通过就发 `skipped`。
- `TestInstanceFactory` / `TestInstancePostProcessor` / `ParameterResolver` / `InvocationInterceptor` / `TestWatcher` 是按固定顺序调用的扩展点，第 8 章逐个拆。

### 2.2 一次完整时序（以 `@SpringBootTest` 方法为例）

```text
1  Surefire 扫描 target/test-classes，按 **/*Test.java 等 pattern 生成 class selectors
2  Launcher.discover() → jupiter-engine 解析出 ClassDescriptor + MethodDescriptor
3  ExecutionCondition 求值：@EnabledOnOs / @ActiveProfiles(不是条件)/ @Disabled …
4  SpringExtension（由 @SpringBootTest 元注解带入）作为 BeforeAllCallback 启动
     TestContextBootstrapper → MergedContextConfiguration → ContextCache 查找/创建
     ApplicationContext
5  TestInstanceFactory 创建测试实例（PER_METHOD 默认每个方法一个）
6  DependencyInjectionTestExecutionListener 做 @Autowired / @MockitoBean 注入
7  BeforeEachCallback 扩展 → @BeforeEach 方法 → BeforeTestExecutionCallback
8  InvocationInterceptor.interceptTestMethod() 包住真正的 @Test 方法
9  断言抛出 AssertionFailedError → TestExecutionExceptionHandler 可拦截
10 AfterTestExecutionCallback → @AfterEach → AfterEachCallback → TestWatcher
11 TransactionalTestExecutionListener 按 @Transactional / @Rollback 决定提交或回滚
12 DirtiesContextTestExecutionListener 按 @DirtiesContext 决定是否从缓存移除上下文
13 AfterAllCallback 扩展（含 ContextCache 的关闭） → EngineExecutionListener.finished
```

**两个由此推出的实用结论**：

- `@BeforeAll` 之所以默认必须 `static`，是因为默认 `PER_METHOD` 生命周期下，执行 `BeforeAllCallback` 时还没有任何测试实例。改成 `@TestInstance(PER_CLASS)` 才可以写成非静态。
- `@Transactional` 的回滚发生在**测试方法返回之后**（TestExecutionListener），所以测试内部能查到自己刚插入的数据，而下一个测试看不到——这正是 `DataJpaSliceTest` 用 `@Order` 验证的行为。

### 2.3 引擎选择速查

| 你想写什么 | 需要的引擎 | 引入方式 |
| --- | --- | --- |
| `@Test` / `@ParameterizedTest` / `@TestFactory` | jupiter-engine | `spring-boot-starter-test` 已带 |
| `@Suite` + `@SelectClasses` 聚合 | suite-engine | 显式 `junit-platform-suite-engine` |
| 遗留 JUnit 4 `@RunWith` | vintage-engine | 显式 + `junit:junit:4` |
| 自定义测试引擎 | 实现 `TestEngine` | `META-INF/services` 注册 |

---

## 3. 生命周期、实例模型与嵌套测试

### 3.1 四级回调与两种实例生命周期

| 注解 | 执行时机 | 默认是否 static | 典型用途 |
| --- | --- | --- | --- |
| `@BeforeAll` | 当前容器（类/`@Nested` 类）所有测试之前 | 是（PER_METHOD 下） | 启动昂贵资源、初始化静态状态 |
| `@BeforeEach` | 每个测试之前 | 否 | 造 fixture、重置 mock |
| `@AfterEach` | 每个测试之后 | 否 | 清理临时文件、关闭连接 |
| `@AfterAll` | 当前容器所有测试之后 | 是 | 释放昂贵资源 |

`@TestInstance(Lifecycle.PER_CLASS)` 把「每个方法一个实例」改成「整个类一个实例」，好处是 `@BeforeAll` 可非静态、实例字段可跨方法共享（**也意味着共享可变状态，慎用**）。它还能让 `@Nested` 内部类不必 static。

### 3.2 主要代码：`LifecycleTest`

```java
@DisplayNameGeneration(DisplayNameGenerator.ReplaceUnderscores.class)
@TestMethodOrder(MethodOrderer.OrderAnnotation.class)
@Tag("core")
class LifecycleTest {

    private static final List<String> EVENTS = new ArrayList<>();
    private final Calculator calculator = new Calculator();

    @BeforeAll static void beforeAll() { EVENTS.add("beforeAll"); }
    @BeforeEach void beforeEach(TestInfo info) { EVENTS.add("beforeEach:" + info.getDisplayName()); }
    @AfterEach  void afterEach()  { EVENTS.add("afterEach"); }
    @AfterAll   static void afterAll() { EVENTS.add("afterAll"); }

    @Test @Order(1)
    @DisplayName("TestInfo 与 TestReporter 注入")
    void firstTest(TestInfo info, TestReporter reporter) {
        reporter.publishEntry("phase", "first");   // 进入 XML 报告的 system-out
        assertEquals(3, calculator.add(1, 2));
        assertTrue(info.getDisplayName().contains("TestInfo"));
        assertTrue(info.getTags().contains("core"));      // 标签可通过 TestInfo 读取
        assertTrue(info.getTestMethod().isPresent());
    }

    @Nested
    class NestedScopes {
        @BeforeEach void innerBeforeEach() { EVENTS.add("nested:beforeEach"); }
        @Test void nestedInheritsOuterCallbacks() {
            assertTrue(EVENTS.contains("beforeAll"));        // 外层回调对 @Nested 生效
            assertTrue(EVENTS.contains("nested:beforeEach"));
        }
    }

    @Test @Order(4)
    void tempDirParameter(@TempDir Path tempDir) throws IOException {
        Path file = tempDir.resolve("sample.txt");
        Files.writeString(file, "junit");
        assertEquals("junit", Files.readString(file));   // 目录在测试后自动清理
    }

    @Test @Order(5)
    @Disabled("演示 @Disabled：该方法会被计入 skipped，不参与失败判定")
    void intentionallyDisabled() { throw new AssertionError("must never run"); }
}
```

要点：

- **`TestInfo` / `TestReporter` / `RepetitionInfo` / `TestWatcher` 都是 JUnit 内置 `ParameterResolver`**，可以直接写在参数列表里；参数化测试里它们必须放在**最后**，否则会被当成数据源参数。
- **`@Nested` 会继承外层的扩展与 `@BeforeEach`**，但有自己的实例与生命周期；外层 `@TestMethodOrder` 不约束内部顺序。
- **`@DisplayName` 与 `@DisplayNameGeneration` 冲突时 `@DisplayName` 优先**。`ReplaceUnderscores` 把方法名里的 `_` 换成空格，适合 `should_reject_null_name()` 这种命名。
- **不要依赖 `@Order` 表达业务依赖**。它只适合「演示」或「先跑便宜的再跑贵的」；测试之间应当彼此独立。本工程只在 `DataJpaSliceTest` 里用它验证「上一个测试确实回滚了」。

### 3.3 顺序控制

```java
@TestMethodOrder(MethodOrderer.OrderAnnotation.class)   // @Order(1) 数值小的先跑
@TestMethodOrder(MethodOrderer.DisplayName.class)       // 按 @DisplayName 字典序
@TestMethodOrder(MethodOrderer.MethodName.class)        // 按方法名 + 参数类型
@TestMethodOrder(MethodOrderer.Random.class)            // 随机，可用 junit.jupiter.testmethod.order.default 配种子
@TestMethodOrder(CustomOrderer.class)                   // 自定义 MethodOrderer 实现
```

`MethodOrderer.Random` 是发现「隐式执行顺序依赖」的好工具：本地全绿、随机顺序就挂，说明有共享状态泄漏。

---

## 4. 断言与假设：失败、中止、超时三种语义

### 4.1 `Assertions` 全族

| 类别 | 方法 | 说明 |
| --- | --- | --- |
| 相等 | `assertEquals` / `assertNotEquals` | 重载支持 `Object`、`double/float` + `delta`、带 `String`/`Supplier<String>` 消息 |
| 同一性 | `assertSame` / `assertNotSame` | 比较引用 |
| 布尔/空 | `assertTrue` / `assertFalse` / `assertNull` / `assertNotNull` | — |
| 集合 | `assertArrayEquals` / `assertIterableEquals` / `assertLinesMatch` | `assertLinesMatch` 支持 `>> regex >>` 快进标记 |
| 分组 | `assertAll(String heading, Executable...)` | **一次报告所有失败**，而不是第一个就停 |
| 异常 | `assertThrows` / `assertThrowsExactly` / `assertDoesNotThrow` | `Exactly` 要求精确类型，不允许子类 |
| 超时 | `assertTimeout` / `assertTimeoutPreemptively` | 前者同线程「事后判定」，后者另起线程并中断 |
| 类型 | `assertInstanceOf` | 返回强转后的对象，便于继续断言 |
| 强制失败 | `fail(...)` | 用于「不该走到这里」的分支 |

```java
@Test
void groupedAssertionsReportAllFailures() {
    assertAll("calculator contract",
            () -> assertEquals(3, calculator.add(1, 2)),
            () -> assertTrue(calculator.isPrime(2)),
            () -> assertEquals(120L, calculator.factorial(5)),
            () -> assertFalse(TextTools.isBlank("x")));
}

@Test
void exceptionFamily() {
    IllegalArgumentException ex = assertThrows(IllegalArgumentException.class,
            () -> calculator.divide(1, 0));
    assertTrue(ex.getMessage().contains("zero"));
    assertThrowsExactly(IllegalArgumentException.class, () -> calculator.divide(1, 0));
    assertThrows(ArithmeticException.class,
            () -> calculator.add(Integer.MAX_VALUE, 1));   // Math.addExact 溢出
    assertEquals(5, assertDoesNotThrow(() -> calculator.divide(10, 2)));
}

@Test
void timeoutFamily() {
    assertTimeout(Duration.ofMillis(300), () -> Thread.sleep(5L));
    assertTimeoutPreemptively(Duration.ofMillis(300), () -> Thread.sleep(5L));
}
```

**`assertTimeout` vs `assertTimeoutPreemptively` 是最容易用错的一对**：

| | `assertTimeout` | `assertTimeoutPreemptively` |
| --- | --- | --- |
| 线程 | 与测试同线程 | 另起线程 |
| 超时后 | 等代码自己跑完再判定失败 | 立即 `interrupt` 并返回失败 |
| `ThreadLocal` / Spring 上下文 | 可见 | **不可见** |
| 适用 | 常规逻辑 | 可能死循环、需要强制打断的代码 |

在 Spring 测试里乱用 preemptive 版本，会因为新线程拿不到 `TestContext` / 事务绑定而出现诡异失败。

### 4.2 AssertJ：为什么要同时会两套

`spring-boot-starter-test` 自带 AssertJ 3.27.7。它不是替代 JUnit 断言，而是补上「可读的链式断言」：

```java
assertThat(List.of(1, 2, 3)).hasSize(3).contains(2).startsWith(1);
assertThatThrownBy(() -> calculator.divide(1, 0))
        .isInstanceOf(IllegalArgumentException.class)
        .hasMessageContaining("zero");
```

经验规则：**简单的相等/布尔用 JUnit 断言（失败信息最干净）；集合、异常链、抽取字段、软断言用 AssertJ**。不要在一个项目里把 `assertEquals(expected, actual)` 写成 `assertThat(actual).isEqualTo(expected)` 之外的第四种风格。

### 4.3 `Assumptions`：aborted ≠ failed

```java
@Test
void assumeTrueContinuesWhenPreconditionHolds() {
    int javaMajor = Integer.parseInt(System.getProperty("java.specification.version", "21"));
    assumeTrue(javaMajor >= 17, "this sample targets JDK 17+");
    assertEquals(4, 2 + 2);
}

@Test
void assumingThatRunsOnlyTheMatchingBranch() {
    AtomicBoolean ran = new AtomicBoolean(false);
    assumingThat(false, () -> ran.set(true));       // 不执行，也不会中止测试
    assertTrue(!ran.get());
    assumingThat(true, () -> assertEquals("ok", "ok"));
}
```

| | 失败 `AssertionFailedError` | 中止 `TestAbortedException` |
| --- | --- | --- |
| 报告状态 | `failed`（红） | `skipped/aborted`（灰） |
| CI 是否阻断 | 是 | 否 |
| 用途 | 产品行为不符合预期 | 前置条件不满足（缺环境变量、OS 不匹配） |

`@EnabledOnOs` 等条件注解本质就是引擎级的 `ExecutionCondition`，等价于「在测试开始前假设不成立」，但更声明式、更可过滤。

---

## 5. 参数化测试：把数据从代码里拆出来

### 5.1 一个 `@ParameterizedTest` 的生命周期

```text
@ParameterizedTest 方法（本身是"容器"）
  └─ 每个 Arguments 生成一个 invocation（子 TestDescriptor）
       ├─ @BeforeEach / @AfterEach 对每个 invocation 各跑一次   ← 重要
       ├─ 参数解析：Source → 隐式/显式转换 → 方法参数
       ├─ 内置参数（TestInfo 等）由 ParameterResolver 补在最后
       └─ name 模板渲染：{index} {0} {1} {arguments} {displayName} …
```

因为 `@BeforeEach` 是**每个 invocation 一次**，把昂贵初始化放进 `@BeforeAll` 或 `@BeforeAll` + `PER_CLASS` 更划算。

### 5.2 全部数据源（本工程逐个跑通）

| 注解 | 提供什么 | 本工程示例 |
| --- | --- | --- |
| `@ValueSource` | 基本类型 / `String` / `Class` 数组 | `ints`、`strings`、`booleans`、`classes` |
| `@NullSource` | 单个 `null` | `nullOnly` |
| `@EmptySource` | 空串 / 空集合 / 空数组 | 与 `@NullAndEmptySource` 合并使用 |
| `@NullAndEmptySource` | `null` + 空值，可与其它 Source 叠加 | 空串/空白串校验 |
| `@EnumSource` | 枚举常量，支持 `INCLUDE`/`EXCLUDE`/`MATCH_ALL`/`MATCH_NONE` 与 `from`/`to` 范围 | `Month.JANUARY/MARCH/DECEMBER` |
| `@CsvSource` | 行内 CSV，多列 → 多参数 | 加法表、`nullValues`、文本块 `textBlock` |
| `@CsvFileSource` | classpath/文件路径 CSV | `users.csv` + `numLinesToSkip = 1` |
| `@MethodSource` | 静态工厂方法返回 `Stream<Arguments>` / `Iterable` / `Iterator` | 命名引用 + 同名约定两种写法 |
| `@FieldSource` | 静态字段（5.11+） | 见速查表 |
| `@ArgumentsSource` | 自定义 `ArgumentsProvider` | `LabelArgumentsProvider` |
| `@Arguments` 组合 | 多个 Source 叠加时参数合并 | `@NullAndEmptySource` + `@ValueSource` |

```java
@ParameterizedTest(name = "[{index}] {0} + {1} = {2}")
@CsvSource({"1, 2, 3", "0, 0, 0", "-1, 1, 0", "2147483646, 1, 2147483647"})
void csvSource(int a, int b, int expected) {
    assertEquals(expected, calculator.add(a, b));
}

@ParameterizedTest
@CsvSource(value = {"null, true", "'', true", "'  ', true", "abc, false"},
           nullValues = "null")
void csvSourceNullValues(String input, boolean blankExpected) {
    assertEquals(blankExpected, TextTools.isBlank(input));
}

@ParameterizedTest
@NullAndEmptySource
@ValueSource(strings = {" ", "  \t  "})
void nullEmptyAndBlank(String value) {
    assertTrue(TextTools.isBlank(value));       // 4 个 invocation
}

@ParameterizedTest
@EnumSource(value = Month.class, mode = EnumSource.Mode.MATCH_ALL,
            names = "^(JANUARY|FEBRUARY)$")
void enumSourceRegex(Month month) { assertTrue(month.getValue() <= 2); }

@ParameterizedTest(name = "{index}: {0}, age={1}, adult={2}")
@CsvFileSource(resources = "/users.csv", numLinesToSkip = 1)
void csvFileSource(String name, int age, boolean adult) {
    assertEquals(adult, age >= 18, "row for " + name);
}

@ParameterizedTest
@MethodSource("userProvider")
void methodSourceByName(String name, int age, boolean adult) { /* ... */ }

static Stream<Arguments> userProvider() {
    return Stream.of(arguments("Explicit-A", 20, true), arguments("Explicit-B", 16, false));
}

@ParameterizedTest
@MethodSource                                     // 无值 → 找同名静态方法
void methodSourceByConvention(int candidate) { assertTrue(calculator.isPrime(candidate)); }
static Stream<Integer> methodSourceByConvention() { return Stream.of(2, 13, 31); }

@ParameterizedTest
@ArgumentsSource(LabelArgumentsProvider.class)
void argumentsSource(String label) { assertTrue(label.startsWith("provider-")); }

static class LabelArgumentsProvider implements ArgumentsProvider {
    @Override
    public Stream<? extends Arguments> provideArguments(ExtensionContext context) {
        return Stream.of(arguments("provider-1"), arguments("provider-2"));
    }
}
```

### 5.3 参数转换：从字符串到方法参数

JUnit 的转换顺序是：**隐式转换 → `@ConvertWith` / `JavaTimeConversionPattern` → 聚合器**。

```java
// (1) 隐式转换：String -> int / boolean / Enum / File / Path / URI / UUID / LocalDate …
@ParameterizedTest
@ValueSource(strings = {"0", "1", "7", "20"})
void implicitStringToInt(int value) {
    assertEquals(value, calculator.parseOrZero(String.valueOf(value)));
}

// (2) 日期格式：@JavaTimeConversionPattern
@ParameterizedTest
@ValueSource(strings = "2026-12-06")
void javaTimeConversion(@JavaTimeConversionPattern("yyyy-MM-dd") LocalDate date) {
    assertEquals(2026, date.getYear());
}

// (3) 自定义转换器：SimpleArgumentConverter
record Pair(String key, int value) {}

static class PairConverter extends SimpleArgumentConverter {
    @Override
    protected Object convert(Object source, Class<?> targetType)
            throws ArgumentConversionException {
        String[] parts = String.valueOf(source).split(":");
        if (parts.length != 2) throw new ArgumentConversionException("expected key:value");
        return new Pair(parts[0], Integer.parseInt(parts[1]));
    }
}

@ParameterizedTest
@ValueSource(strings = {"alpha:1", "beta:2"})
void explicitConverter(@ConvertWith(PairConverter.class) Pair pair) {
    assertTrue(pair.value() > 0);
}

// (4) 聚合：把整行参数作为一个对象读取
@ParameterizedTest
@CsvSource({"JAVA, 21, 5"})
void argumentsAccessor(ArgumentsAccessor accessor) {
    assertEquals("JAVA", accessor.getString(0));
    assertEquals(21, accessor.getInteger(1));
    assertEquals(3, accessor.size());
}
```

自定义复用型聚合用 `@AggregateWith(MyAggregator.class)`（实现 `ArgumentsAggregator`），比在每个方法里手工 `accessor.get*` 更干净。

### 5.4 `name` 模板占位符

| 占位符 | 含义 |
| --- | --- |
| `{displayName}` | 方法本身的显示名 |
| `{index}` | 从 1 开始的 invocation 序号 |
| `{arguments}` | 全部参数逗号连接 |
| `{0}` `{1}` … | 第 n 个参数 |
| `{argumentsWithNames}` | 带参数名的列表（需 `-parameters` 编译，本工程 `maven-compiler-plugin` 已开） |

### 5.5 5.12 新增的三个保护参数

`javap` 核对到的 `@ParameterizedTest` 属性：`name`、`autoCloseArguments`、`allowZeroInvocations`、`argumentCountValidation`。

- `autoCloseArguments = true`：invocation 结束后自动关闭实现了 `AutoCloseable` 的参数（避免每行数据泄漏一个连接）。
- `allowZeroInvocations = false`（默认）：数据源为空时**直接失败**，防止「@CsvFileSource 路径写错 → 0 个用例却全绿」这种最危险的假绿。
- `argumentCountValidation`：控制参数个数与 Source 列数不一致时的严格程度。

> 强烈建议：给所有参数化测试显式写 `name`，并保留 `allowZeroInvocations` 默认 false。本工程 `ParameterizedSourcesTest` 一个文件产生了 **56 个用例**，靠的就是命名模板让失败能一眼定位到哪一行数据。

---

## 6. 动态测试、重复测试、超时、临时目录

### 6.1 `@TestFactory`：运行时才决定有几个测试

`@ParameterizedTest` 的数据在**发现阶段**就确定；`@TestFactory` 则在**执行阶段**返回 `Stream<DynamicTest>` / `Collection<DynamicNode>`，用例数量可以由文件内容、数据库查询结果决定。

```java
@TestFactory
Stream<DynamicTest> dynamicTestsFromStream() {
    return IntStream.rangeClosed(1, 8)
            .mapToObj(n -> dynamicTest("isPrime(" + n + ")",
                    () -> assertEquals(isPrimeReference(n), calculator.isPrime(n))));
}

@TestFactory
Collection<DynamicNode> dynamicContainersWithNestedNodes() {
    return List.of(
        dynamicContainer("palindrome group", Stream.of(
            dynamicTest("racecar is a palindrome",
                    () -> assertTrue(TextTools.isPalindrome("racecar"))),
            dynamicTest("hello is not a palindrome",
                    () -> assertFalse(TextTools.isPalindrome("hello"))))),
        dynamicContainer("blank group", List.of(
            dynamicTest("null is blank", () -> assertTrue(TextTools.isBlank(null))))));
}
```

限制要记牢：`@TestFactory` 方法本身**不是**测试，不能是 `private`/`static`，返回类型必须是 `Stream`/`Collection`/`Iterable`/`Iterator`/`DynamicNode[]` 之一；**`@BeforeEach`/`@AfterEach` 对整个 factory 只跑一次，不是对每个动态用例**（这是与参数化测试最大的差别）。动态用例也**不支持** `ParameterResolver` 之外的生命周期回调。

### 6.2 `@RepeatedTest`

```java
@RepeatedTest(value = 3, name = "repetition {currentRepetition}/{totalRepetitions} :: {displayName}")
void repeatedTest(RepetitionInfo repetitionInfo, TestInfo testInfo) {
    assertTrue(repetitionInfo.getCurrentRepetition() >= 1);
    assertEquals(3, repetitionInfo.getTotalRepetitions());
    assertTrue(testInfo.getDisplayName().contains("repetition"));
}
```

`name` 占位符：`{displayName}`、`{currentRepetition}`、`{totalRepetitions}`。`javap` 显示 5.12 还有 `failureThreshold`（默认 `Integer.MAX_VALUE`）：累计失败达到阈值后跳过剩余重复，适合「跑 100 次找偶发竞态」时快速止损。

### 6.3 三种「超时」不要混用

| 手段 | 层级 | 语义 |
| --- | --- | --- |
| `@Timeout(value, unit, threadMode)` | 类 / 方法 | 引擎级超时，`threadMode` 可指定 `SAME_THREAD` / `SEPARATE_THREAD` |
| `assertTimeout(Duration, Executable)` | 断言 | 同线程，跑完再判定 |
| `assertTimeoutPreemptively(Duration, Executable)` | 断言 | 独立线程 + 中断 |

```java
@Test
@Timeout(value = 2, unit = TimeUnit.SECONDS)
void methodLevelTimeout() throws InterruptedException { Thread.sleep(10L); }
```

`@Timeout` 可用 `junit.jupiter.execution.timeout.default` 设全局默认，还能用 `junit.jupiter.execution.timeout.testable.method.default` 之类按类别覆盖；类级 `@Timeout` 会被方法级覆盖。

### 6.4 `@TempDir`

```java
@TempDir(cleanup = CleanupMode.ON_SUCCESS)
Path sharedTempDir;                 // 字段注入，每个测试方法一个新目录

@Test void tempDirParameter(@TempDir Path tempDir) throws IOException { /* 参数注入 */ }
```

`javap` 核对的属性只有两个：`factory()`（自定义 `TempDirFactory`，可指向内存文件系统）与 `cleanup()`（`ALWAYS` / `ON_SUCCESS` / `NEVER`）。默认 `ALWAYS`；**排查失败现场时把 `cleanup` 设为 `ON_SUCCESS` 或 `NEVER`**，失败用例的临时文件就会留下。

---

## 7. 条件执行：让测试自己决定跑不跑

所有 `@Enabled*` / `@Disabled*` 都是 `ExecutionCondition` 的声明式封装，求值发生在实例化之前，结果记为 `skipped`。

| 注解 | 关键参数 | 判定依据 |
| --- | --- | --- |
| `@EnabledOnOs` / `@DisabledOnOs` | `value`（`OS.WINDOWS/LINUX/MAC/AIX/SOLARIS/OTHER`）、`architectures` | `os.name`、`os.arch` |
| `@EnabledOnJre` / `@DisabledOnJre` | `value`（`JRE.JAVA_8 … JAVA_21`、`OTHER`）、`versions`（5.12） | `java.version` |
| `@EnabledForJreRange` / `@DisabledForJreRange` | `min` / `max` / `minVersion` / `maxVersion` | 版本区间（含端点） |
| `@EnabledIfSystemProperty` / `@DisabledIfSystemProperty` | `named`、`matches`（正则）、`disabledReason` | `System.getProperty` |
| `@EnabledIfEnvironmentVariable` / `@DisabledIfEnvironmentVariable` | `named`、`matches`、`disabledReason` | `System.getenv` |
| `@EnabledIf` / `@DisabledIf`（5.7+，5.9 起部分废弃） | `value`（方法名） | 自定义布尔方法 |
| `@EnabledInNativeImage` / `@DisabledInNativeImage` | — | GraalVM native image |
| `@Isolated` | — | 不是条件，但效果类似：整类独占执行 |

```java
@Test @EnabledOnOs({OS.WINDOWS, OS.LINUX})   void enabledOnWindowsOrLinux() {}
@Test @DisabledOnOs(OS.SOLARIS)              void disabledOnlyOnSolaris() {}
@Test @EnabledOnJre(JRE.JAVA_21)             void enabledOnJdk21() {}
@Test @DisabledOnJre({JRE.JAVA_8, JRE.JAVA_11}) void disabledOnLegacyJdks() {}
@Test @EnabledForJreRange(min = JRE.JAVA_17) void enabledFromJava17Onwards() {}
@Test @EnabledIfSystemProperty(named = "java.specification.version", matches = "2[0-9]")
void enabledBySystemProperty() {}
@Test @DisabledIfEnvironmentVariable(named = "JUNIT_DEMO_NEVER_DEFINED", matches = ".*")
void disabledByEnvironmentVariable() {}
```

本工程 `ConditionalTest` 的 9 个条件**全部在 Windows 11 与麒麟 V10 SP3 上求值为「启用」**，因此没有偷偷跳过任何一个用例——这是刻意的：条件注解很容易写出「在我机器上跳过、在 CI 上全跳过」的假覆盖。

**自定义条件**就是实现 `ExecutionCondition` 并用 `@ExtendWith` 注册：

```java
public class HasDockerCondition implements ExecutionCondition {
    @Override
    public ConditionEvaluationResult evaluateExecutionCondition(ExtensionContext ctx) {
        return dockerAvailable()
                ? ConditionEvaluationResult.enabled("Docker reachable")
                : ConditionEvaluationResult.disabled("Docker not available");
    }
}
```

还可以用 `junit.jupiter.conditions.deactivate=org.junit.*DisabledOnOs` 全局停用某类条件（CI 上强制跑全量时有用）。

---

## 8. 扩展模型：JUnit 真正的扩展点

JUnit 5 与 JUnit 4 的根本差别是**用组合代替继承**：没有 `TestRule`/`Runner` 的强绑定，只有一组细粒度接口 + 统一的注册机制。

### 8.1 扩展接口全景

| 接口 | 关键方法 | 时机 |
| --- | --- | --- |
| `BeforeAllCallback` / `AfterAllCallback` | `beforeAll` / `afterAll` | 容器前后（**仅类级/静态注册才收到**） |
| `BeforeEachCallback` / `AfterEachCallback` | `beforeEach` / `afterEach` | 每测试前后 |
| `BeforeTestExecutionCallback` / `AfterTestExecutionCallback` | `beforeTestExecution` / `afterTestExecution` | 紧贴测试方法（在 `@BeforeEach` 之后） |
| `TestInstanceFactory` / `TestInstancePostProcessor` | `createTestInstance` / `postProcessTestInstance` | 实例化、依赖注入 |
| `ParameterResolver` | `supportsParameter` / `resolveParameter` | 参数注入 |
| `TestExecutionExceptionHandler` | `handleTestExecutionException` | 可吞掉/改写异常 |
| `InvocationInterceptor` | `interceptTestMethod` 等 7 个 | 包住各种调用 |
| `TestWatcher` | `testSuccessful` / `testFailed` / `testAborted` / `testDisabled` | 结果通知（**不能改变结果**） |
| `ExecutionCondition` | `evaluateExecutionCondition` | 决定跑不跑 |
| `TestTemplateInvocationContextProvider` | `provideTestTemplateInvocationContexts` | 展开 `@TestTemplate` |
| `ArgumentsSource` 侧 | `ArgumentsProvider` / `ArgumentConverter` / `ArgumentsAggregator` | 参数化数据源 |

### 8.2 三种注册方式

```java
// (1) 声明式：注解可写在类、方法，或作为元注解组合
@ExtendWith(TraceExtension.class)
class ExtensionShowcaseTest { ... }

// (2) 编程式：static 字段 = 类级生命周期；实例字段 = 方法级生命周期
@RegisterExtension static final StopwatchExtension CLASS_WATCH = new StopwatchExtension("class");
@RegisterExtension final       StopwatchExtension METHOD_WATCH = new StopwatchExtension("method");

// (3) 组合注解：把 @Tag + @ExtendWith + @Timeout 收成一个业务语义
@Target({ElementType.TYPE, ElementType.METHOD})
@Retention(RetentionPolicy.RUNTIME)
@Tag("smoke")
@ExtendWith(TraceExtension.class)
@Timeout(5)
@interface SmokeTest {}
```

`@RegisterExtension` 的价值在于**能给扩展实例传构造参数**（如上面的 `scope` 字符串），声明式注册做不到。

### 8.3 完整扩展实现（本工程真实代码）

```java
// src/test/java/com/example/junit/jupiter/support/TraceExtension.java
public class TraceExtension implements
        BeforeAllCallback, BeforeEachCallback, BeforeTestExecutionCallback,
        AfterTestExecutionCallback, AfterEachCallback, AfterAllCallback, TestWatcher {

    public static final List<String> EVENTS = new CopyOnWriteArrayList<>();

    @Override public void beforeAll(ExtensionContext c) { EVENTS.add("beforeAll"); }
    @Override public void beforeEach(ExtensionContext c) { EVENTS.add("beforeEach"); }
    @Override public void beforeTestExecution(ExtensionContext c) { EVENTS.add("beforeTestExecution"); }
    @Override public void afterTestExecution(ExtensionContext c) { EVENTS.add("afterTestExecution"); }
    @Override public void afterEach(ExtensionContext c) { EVENTS.add("afterEach"); }
    @Override public void afterAll(ExtensionContext c) { EVENTS.add("afterAll"); }
    @Override public void testSuccessful(ExtensionContext c) { EVENTS.add("testSuccessful"); }
    @Override public void testFailed(ExtensionContext c, Throwable t) { EVENTS.add("testFailed"); }
    @Override public void testDisabled(ExtensionContext c, Optional<String> r) { EVENTS.add("testDisabled"); }
    @Override public void testAborted(ExtensionContext c, Throwable t) { EVENTS.add("testAborted"); }
}
```

`ParameterResolver`（自定义参数注解）：

```java
@Target(ElementType.PARAMETER) @Retention(RetentionPolicy.RUNTIME)
@interface RandomInt { int value() default 100; }

public static class RandomIntResolver implements ParameterResolver {
    public boolean supportsParameter(ParameterContext pc, ExtensionContext ec) {
        return pc.isAnnotated(RandomInt.class) && pc.getParameter().getType() == int.class;
    }
    public Object resolveParameter(ParameterContext pc, ExtensionContext ec) {
        return new Random(42L).nextInt(pc.findAnnotation(RandomInt.class).orElseThrow().value());
    }
}
```

`TestExecutionExceptionHandler`（扩展可以让一个抛异常的方法「通过」——能力越大越要慎用）：

```java
public static class SwallowKnownExceptionHandler implements TestExecutionExceptionHandler {
    public void handleTestExecutionException(ExtensionContext c, Throwable t) throws Throwable {
        if (t instanceof IllegalStateException && "swallow-me".equals(t.getMessage())) return;
        throw t;                       // 其余异常原样抛出，保留因果链
    }
}
```

`InvocationInterceptor`（5.12 的真实签名，`javap` 核对过——返回 `void`，参数是 `Invocation<Void>`，不是泛型 `<T> T`）：

```java
public static class CountingInterceptor implements InvocationInterceptor {
    @Override
    public void interceptTestMethod(InvocationInterceptor.Invocation<Void> invocation,
                                    ReflectiveInvocationContext<Method> invocationContext,
                                    ExtensionContext extensionContext) throws Throwable {
        INTERCEPTED.incrementAndGet();
        invocation.proceed();          // 不调用 proceed() = 跳过整个测试
    }
}
```

### 8.4 实测踩到并修复的两个真问题

**问题 A：`BeforeAllCallback` 收不到。** 最初只在方法上用 `@SmokeTest`（内含 `@ExtendWith(TraceExtension.class)`），断言 `EVENTS.contains("beforeAll")` 失败。原因：方法级扩展在**发现该方法的 invocation 时**才注册，早过了类级 `beforeAll` 的时点。修复是把它同时注册到类级。

**问题 B：类级注解引用自身嵌套类编译不过。** 把 `@ExtendWith(TraceExtension.class)` 写在 `class ExtensionShowcaseTest` 上、而 `TraceExtension` 又是这个类的 `static` 嵌套类时，`javac` 报：

```
[ERROR] ...ExtensionShowcaseTest.java:[43,13] 找不到符号
  符号: 类 TraceExtension
```

因为类声明上的注解解析时，该类的成员类型尚未进入作用域。**修复**：把扩展类拆到独立编译单元 `jupiter/support/TraceExtension.java`。这也是为什么本工程里 `TraceExtension` 单独放一个文件——不是为了好看，是编译约束。

> 这两件事在多数「JUnit 教程」里不会写，但它们是扩展模型最容易浪费半小时的地方。

---

## 9. 测试模板、并行执行与 Suite

### 9.1 `@TestTemplate`：自己造 invocation

`@TestTemplate` 方法本身不执行，由 `TestTemplateInvocationContextProvider` 展开成 N 个 invocation，每个可以带**自己的显示名和额外扩展**——Spring 的 `@SqlTest`、`@RepeatedTest`、`@ParameterizedTest` 底层都是这个机制。

```java
@TestTemplate
@ExtendWith(LabelTemplateProvider.class)
void testTemplateWithCustomInvocationContexts(String label) {
    assertTrue(Set.of("A", "B", "C").contains(label));
}

public static class LabelTemplateProvider implements TestTemplateInvocationContextProvider {
    public boolean supportsTestTemplate(ExtensionContext ctx) { return true; }

    public Stream<TestTemplateInvocationContext> provideTestTemplateInvocationContexts(
            ExtensionContext ctx) {
        return Stream.of(contextFor("A"), contextFor("B"), contextFor("C"));
    }

    private TestTemplateInvocationContext contextFor(String label) {
        return new TestTemplateInvocationContext() {
            public String getDisplayName(int i) { return "invocation-" + i + "-" + label; }
            public List<Extension> getAdditionalExtensions() {
                return List.of(new ParameterResolver() {
                    public boolean supportsParameter(ParameterContext pc, ExtensionContext ec) {
                        return pc.getParameter().getType() == String.class;
                    }
                    public Object resolveParameter(ParameterContext pc, ExtensionContext ec) {
                        return label;
                    }
                });
            }
        };
    }
}
```

### 9.2 并行执行：能开，但 Spring 项目要加锁

完整配置参数（`junit-platform.properties`）：

```properties
junit.jupiter.execution.parallel.enabled=true
# 默认执行模式：same_thread（保守）或 concurrent
junit.jupiter.execution.parallel.mode.default=same_thread
# 顶层类之间是否并行（与上一项分开控制）
junit.jupiter.execution.parallel.mode.classes.default=concurrent

# 并行度策略：fixed / dynamic / custom
junit.jupiter.execution.parallel.config.strategy=fixed
junit.jupiter.execution.parallel.config.fixed.parallelism=4
junit.jupiter.execution.parallel.config.fixed.max-pool-size=4
junit.jupiter.execution.parallel.config.fixed.saturate=true
# dynamic 策略用 CPU 核数 * factor
junit.jupiter.execution.parallel.config.dynamic.factor=1
```

`@Execution` 与锁：

```java
@Execution(ExecutionMode.CONCURRENT)          // 类或方法级覆盖默认模式
@ResourceLock(value = "shared-counter", mode = ResourceAccessMode.READ_WRITE,
              target = ResourceLockTarget.CHILDREN)
class ParallelExamples { ... }
```

内置资源常量（`Resources`）：`SYSTEM_PROPERTIES`、`SYSTEM_OUT`、`SYSTEM_ERR`、`LOCALE`、`TIME_ZONE`；写 `System.setProperty` 的测试必须锁 `SYSTEM_PROPERTIES`。`@Isolated` 等价于「独占全部资源」，最省心也最慢。

**为什么本工程把并行关掉**：Spring 的 `ContextCache` 以 `MergedContextConfiguration` 为 key **跨测试类共享同一个 `ApplicationContext`**。两个类并行执行时，`@MockitoBean` 的 reset、`@Sql` 的数据、`@DirtiesContext` 的关闭、`@RecordApplicationEvents` 的事件队列会互相污染。真实项目开并行的正确姿势是：

1. 纯单元测试（不加载 Spring 上下文）放到并行组；
2. Spring 测试类标 `@Execution(SAME_THREAD)` 或 `@ResourceLock(Resources.SYSTEM_PROPERTIES)`；
3. 用 `@Tag` + Surefire `<groups>` 把两类拆到不同 execution；
4. 先跑基线，再逐组打开，观察失败率与耗时，别一次全开。

### 9.3 `@Suite`：需要额外引擎

```xml
<dependency>
    <groupId>org.junit.platform</groupId>
    <artifactId>junit-platform-suite-engine</artifactId>
    <version>1.12.2</version>
    <scope>test</scope>
</dependency>
```

```java
@Suite
@SuiteDisplayName("JUnit Platform Suite demo")
@SelectClasses({SuiteAlphaTest.class, SuiteBetaTest.class})
class SuiteDemoTest {}
```

Suite API 的选择器家族：

| 注解 | 作用 |
| --- | --- |
| `@SelectClasses` / `@SelectMethods` | 指定类 / 指定方法 |
| `@SelectPackages` / `@IncludePackages` / `@ExcludePackages` | 按包扫描 |
| `@SelectClasspathRoots` / `@SelectModules` / `@SelectDirectories` / `@SelectFile` / `@SelectUris` | 按路径 |
| `@IncludeClassNamePatterns` / `@ExcludeClassNamePatterns` | 正则过滤类名 |
| `@IncludeTags` / `@ExcludeTags` | 按 `@Tag` 过滤 |
| `@IncludeEngines` / `@ExcludeEngines` | 限定引擎 |
| `@UseTechnicalNames` / `@ConfigurationParameter` | 显示名 / 传配置参数 |

**实测坑（本工程真的复现了）**：Surefire 会按 `**/*Test.java` 直接发现 `SuiteAlphaTest`/`SuiteBetaTest`，Suite 引擎又把它们聚合执行一次，于是这两个类各跑了两遍。日志里能看到：

```text
Running com.example.junit.suiteonly.SuiteAlphaTest      ← Surefire 直接发现
Running com.example.junit.jupiter.SuiteDemoTest
Running com.example.junit.suiteonly.SuiteAlphaTest      ← Suite 内再跑一次
```

生产环境规避方式：suite 用 `@SelectPackages` 聚合一个专用包，并在 Surefire `<excludes>` 里排除该包；或把 suite 放到独立 Maven 模块，只让 suite 模块参与聚合。

---

## 10. Mockito 与 JUnit 的集成

### 10.1 `MockitoExtension` 与四个注解

```java
@ExtendWith(MockitoExtension.class)
class MockitoShowcaseTest {
    @Mock        UserRepository userRepository;   // mock
    @Mock        Clock clock;                     // 抽象类也能 mock
    @InjectMocks UserService userService;         // 构造器注入两个 mock
    @Captor      ArgumentCaptor<User> userCaptor;
    @Spy         List<String> spyList = new ArrayList<>();

    @Test void registerSavesUserWithInjectedClock() {
        Instant fixed = Instant.parse("2026-01-01T00:00:00Z");
        when(userRepository.findByEmail("alice@example.com")).thenReturn(Optional.empty());
        when(clock.instant()).thenReturn(fixed);
        when(userRepository.save(any(User.class))).thenAnswer(inv -> inv.getArgument(0));

        User saved = userService.register("Alice", "alice@example.com", 20);

        verify(userRepository).findByEmail("alice@example.com");
        verify(userRepository).save(userCaptor.capture());
        verifyNoMoreInteractions(userRepository);
        assertThat(saved.getCreatedAt()).isEqualTo(fixed);
        assertThat(userCaptor.getValue().getEmail()).isEqualTo("alice@example.com");
    }
}
```

`@InjectMocks` 会挑最大的构造器并注入可用的 mock，所以**构造器注入的代码天然好测**（这也是 `UserService` 用构造器注入而非字段注入的原因之一）。

### 10.2 严格 stub：默认 `STRICT_STUBS` 是好事

`MockitoExtension` 默认 `Strictness.STRICT_STUBS`，它会在测试结束时报告「声明了却没用到的 stub」和「参数不匹配的 stub 调用」。这不是噪音，而是防止测试随着代码演进悄悄失效。确实需要放宽时：

```java
@Test
@MockitoSettings(strictness = Strictness.LENIENT)
void lenientStubbingAllowsUnusedStubs() {
    when(userRepository.count()).thenReturn(0L);   // 故意不使用
    assertThat(userService).isNotNull();
}
```

其它值：`WARN`（只警告）、`STRICT_STUBS`（默认）。也可全局在 `mockito-extensions/org.mockito.plugins.MockitoConfiguration` 或 `mockito.properties` 里配。

### 10.3 BDD 风格与 spy

```java
@Test void bddGivenWhenThenStyle() {
    given(userRepository.countByAgeAtLeast(18)).willReturn(7L);
    long adults = userService.countAdults();
    assertThat(adults).isEqualTo(7L);
    then(userRepository).should().countByAgeAtLeast(18);
}

@Test void spyKeepsRealBehaviourAndCanBeStubbed() {
    spyList.add("one"); spyList.add("two");
    verify(spyList, times(2)).add(anyString());
    assertThat(spyList).containsExactly("one", "two");
    doReturn(99).when(spyList).size();       // spy 上用 doReturn，别用 when(spy.size())
    assertThat(spyList.size()).isEqualTo(99);
}
```

`@Spy` 上用 `when(spy.method())` 会**真的调用一次真实方法**（可能产生副作用），这是经典陷阱；用 `doReturn().when(spy).method()` 可避免。

### 10.4 `@Mock` ≠ `@MockitoBean`

| | `@Mock` | `@MockitoBean`（Spring Framework 6.2 / Boot 3.4+） |
| --- | --- | --- |
| 由谁创建 | Mockito（经 `MockitoExtension`） | Spring TestContext 的 `BeanOverride` |
| 作用范围 | 测试类字段 | **替换 `ApplicationContext` 里的一个 Bean** |
| 影响 | 只影响手动注入的对象 | 所有注入该 Bean 的组件都拿到 mock |
| 上下文缓存 | 不参与 | 参与 `MergedContextConfiguration` 的 key（会生成新上下文） |

`@MockBean`/`@SpyBean` 从 Spring Boot 3.4 起被标记为弃用，替代者是 `@MockitoBean` / `@MockitoSpyBean`（包名 `org.springframework.test.context.bean.override.mockito`）。`javap` 核对到 `@MockitoBean` 的属性：`value`、`name`、`types`、`contextName`、`extraInterfaces`、`answers`、`serializable`、`reset`（`MockReset.AFTER`/`BEFORE`/`NONE`）、`enforceOverride`。

---

## 11. Spring TestContext 框架原理

这是理解「为什么 Spring 测试慢 / 为什么 mock 串台」的关键一层。

### 11.1 核心对象

```text
TestContextManager
   ├── TestContext（持有 ApplicationContext、测试实例、缓存的元数据）
   ├── TestContextBootstrapper → MergedContextConfiguration
   │      （由 @ContextConfiguration / @SpringBootTest / @ActiveProfiles /
   │        @TestPropertySource / @MockitoBean / @DirtiesContext 等合并而成，
   │        它同时是 ContextCache 的 key）
   ├── ContextCache（静态、按 MergedContextConfiguration 缓存上下文）
   └── List<TestExecutionListener>（按 Ordered 排序，before/after 成对执行）
```

### 11.2 主要的 `TestExecutionListener`

| Listener | 职责 |
| --- | --- |
| `ServletTestExecutionListener` | 为 `MockMvc` 准备 `MockServletContext` |
| `DirtiesContextBeforeModesTestExecutionListener` | `BEFORE_*` 模式的上下文清理 |
| `DependencyInjectionTestExecutionListener` | `@Autowired` / `@Value` / `@MockitoBean` 注入 |
| `ApplicationEventsTestExecutionListener` | `@RecordApplicationEvents` 的记录与注入 |
| `DirtiesContextTestExecutionListener` | `AFTER_*` 模式的上下文清理 |
| `TransactionalTestExecutionListener` | 依据 `@Transactional` / `@Rollback` / `@Commit` 管理事务 |
| `SqlScriptsTestExecutionListener` | `@Sql` / `@SqlGroup` 脚本执行 |
| `EventPublishingTestExecutionListener` | 发布 `TestContextEvent` |

Spring Boot 额外注册 `BeanOverrideContextCustomizer` 等 `ContextCustomizerFactory`，把 `@MockitoBean` 信息写进 `MergedContextConfiguration`，**因此每个不同的 mock 组合都会产生一个独立的缓存条目**。这解释了为什么滥用 `@MockitoBean` 会让构建越来越慢、内存越来越高。

### 11.3 上下文缓存的三条实践结论

1. **相同配置的测试类共享同一个上下文**，所以第一个 `@SpringBootTest` 慢、后面的快。让同组测试使用**完全一致**的注解组合，能显著减少上下文数量。
2. **任何改变 `MergedContextConfiguration` 的注解都会新建上下文**：不同的 `properties`/`args`/`classes`、不同的 `@ActiveProfiles`、不同的 `@MockitoBean` 集合、不同的 `@TestPropertySource`。
3. **`@DirtiesContext` 是性能杀手**，只在真的修改了不可恢复的全局状态（静态变量、系统属性、注册了 shutdown hook）时使用，并优先用 `methodMode = AFTER_METHOD` 而不是 `classMode = AFTER_CLASS`。

```java
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.NONE)
class ContextLifecycleTest {
    @Autowired ApplicationContext context;

    @Test @DirtiesContext(methodMode = DirtiesContext.MethodMode.AFTER_METHOD)
    void dirtiesContextClosesItAfterThisMethod() { assertThat(context).isNotNull(); }

    @Test void aFreshContextIsProvidedAfterDirtiesContext() {
        assertThat(context.getBean(UserService.class)).isNotNull();
    }
}
```

`@DirtiesContext` 的属性（`javap` 核对）：`methodMode`（`BEFORE_METHOD`/`AFTER_METHOD`）、`classMode`（`BEFORE_CLASS`/`BEFORE_EACH_TEST_METHOD`/`AFTER_EACH_TEST_METHOD`/`AFTER_CLASS`）、`hierarchyMode`（`CURRENT`/`EXHAUSTIVE`）。

### 11.4 SpringExtension 如何接上 JUnit

`@SpringBootTest`、`@WebMvcTest` 等切片注解都元标注了 `@ExtendWith(SpringExtension.class)`。`SpringExtension` 实现 `BeforeAllCallback`（构建 TestContextManager）、`TestInstancePostProcessor`（注入）、`BeforeEachCallback`/`AfterEachCallback`（驱动 listener）、`ParameterResolver`（在测试方法参数上支持 `@Autowired` Bean）等。所以你**不需要**手写 `@ExtendWith(SpringExtension.class)`——除非在纯 `spring-test`（非 Boot）环境里用 `@ContextConfiguration`。

---

## 12. `@SpringBootTest` 全参数详解

`javap` 对 `spring-boot-test-3.5.16.jar` 的真实结果：

```java
public interface SpringBootTest extends Annotation {
    String[] value();                       // = properties 的别名
    String[] properties();                  // 内联属性，键值对字符串数组
    String[] args();                        // 传给 SpringApplication 的命令行参数
    Class<?>[] classes();                   // 显式指定配置类
    WebEnvironment webEnvironment();        // MOCK / RANDOM_PORT / DEFINED_PORT / NONE
    UseMainMethod useMainMethod();          // ALWAYS / NEVER / WHEN_AVAILABLE（Boot 3.4+）
}
```

### 12.1 `webEnvironment` 四选一

| 值 | 是否起 Web 容器 | 拿到什么 | 适用 |
| --- | --- | --- | --- |
| `MOCK`（默认） | 否，用 `MockServletContext` | `MockMvc` / `WebTestClient`（绑定到 mock 上下文） | 绝大多数 Controller 测试，最快 |
| `RANDOM_PORT` | 是，随机端口 | `TestRestTemplate` / `WebTestClient` / `@LocalServerPort` | 需要真实 HTTP、序列化、过滤器链、TLS 语义 |
| `DEFINED_PORT` | 是，`server.port` 指定端口 | 同上 | 需要固定端口（容易冲突，CI 慎用） |
| `NONE` | 否 | 纯 `ApplicationContext` | 只测 Bean 装配、Service、Repository |

`useMainMethod` 决定**是否调用 `main()` 来启动应用**：`ALWAYS` 会走 `SpringApplication.run`（包含你在 main 里做的自定义初始化），`NEVER` 用 `@SpringBootConfiguration` 直接构建上下文，`WHEN_AVAILABLE` 在存在 main 方法时走 main。默认 `NEVER`。

### 12.2 完整示例：把属性栈一次跑通

```java
@SpringBootTest(
        classes = JunitDemoApplication.class,
        webEnvironment = SpringBootTest.WebEnvironment.MOCK,
        properties = { "demo.fromBootProps=boot",
                       "quote.base-url=https://props.example.com" },
        args = { "--demo.fromArgs=args" })
@ActiveProfiles("test")
@TestPropertySource(properties = {
        "demo.fromTestPropertySource=tps",
        "demo.fromBootProps=boot" })          // 与上面同值，见下方说明
class SpringBootContextTest {

    @DynamicPropertySource
    static void dynamicProperties(DynamicPropertyRegistry registry) {
        registry.add("demo.dynamic", () -> "dynamic-value");
    }

    @Autowired ApplicationContext context;
    @Autowired Environment environment;
    @Autowired UserService userService;

    @MockitoBean Clock clock;              // 替换应用里的 Clock @Bean

    @Test void propertySourcesAreAllVisible() {
        assertThat(environment.getProperty("demo.fromBootProps")).isEqualTo("boot");
        assertThat(environment.getProperty("demo.fromTestPropertySource")).isEqualTo("tps");
        assertThat(environment.getProperty("demo.fromArgs")).isEqualTo("args");
        assertThat(environment.getProperty("demo.dynamic")).isEqualTo("dynamic-value");
        assertThat(environment.getProperty("demo.profile-marker"))
                .isEqualTo("from-application-test-yml");   // @ActiveProfiles("test")
        assertThat(environment.getProperty("quote.base-url"))
                .isEqualTo("https://props.example.com");
    }

    @Test @Transactional
    void mockitoBeanOverridesTheRealClock() {
        Instant fixed = Instant.parse("2030-06-01T00:00:00Z");
        when(clock.instant()).thenReturn(fixed);
        assertThat(userService.register("ClockUser", "clock@example.com", 25)
                .getCreatedAt()).isEqualTo(fixed);
        // 测试方法上的 @Transactional 会在结束后回滚，不污染后续测试
    }
}
```

### 12.3 属性优先级：讲能证实的，不编顺序

可验证的事实：

- `@TestPropertySource(properties=...)` 与 `@SpringBootTest(properties=...)` 都属于**测试专属的高优先级属性源**，都高于 `application.yml` 和 `application-{profile}.yml`；
- `@SpringBootTest(args=...)` 以命令行参数形式进入，优先级同样很高；
- `@DynamicPropertySource` 在上下文刷新前动态注册，适合值在运行时才知道的场景（容器端口、临时目录、随机密钥）；
- `@ActiveProfiles("test")` 让 `application-test.yml` 生效。

**两者谁覆盖谁，不要靠猜，也不要写依赖它的测试。** 本工程刻意让 `@SpringBootTest(properties)` 与 `@TestPropertySource` 对 `demo.fromBootProps` 写**相同的值 `boot`**，这样断言与相对顺序无关——这是防御性写法。想在自己的版本上确认，直接打印：

```java
environment.getPropertySources()
           .forEach(ps -> System.out.println("  " + ps.getName()));
```

`@DynamicPropertySource` 方法必须是 `static`，参数是 `DynamicPropertyRegistry`，一个测试类里只能有一个。

### 12.4 `RANDOM_PORT` 的真实 HTTP 集成测试

```java
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
class HttpIntegrationTest {
    @LocalServerPort int port;
    @Autowired TestRestTemplate restTemplate;

    @Test void healthEndpointOverRealHttp() {
        ResponseEntity<Map> response = restTemplate.getForEntity("/api/users/health", Map.class);
        assertThat(port).isGreaterThan(0);
        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.OK);
        assertThat(response.getBody()).containsEntry("status", "UP");
    }

    @Test void unknownUserReturns404OverRealHttp() {
        ResponseEntity<Map> response = restTemplate.getForEntity("/api/users/987654", Map.class);
        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.NOT_FOUND);
        assertThat(response.getBody()).containsKey("error");
    }
}
```

`TestRestTemplate` 相对裸 `RestTemplate` 的关键区别：**不抛 4xx/5xx 异常**（便于断言错误响应）、自动解析相对 URL 到随机端口、可带认证。若用 WebFlux 栈则换 `WebTestClient`（`@AutoConfigureWebTestClient`）。

---

## 13. 测试切片矩阵：每一层只加载它需要的 Bean

「切片」的本质是 `@TypeExcludeFilters` + `@AutoConfigureXxx` + `@ImportAutoConfiguration`：只扫描特定类型的组件，只启用特定的自动配置。所以 `@WebMvcTest` 里**没有** `@Service`、`@Repository`，必须自己用 `@MockitoBean` 补上依赖。

### 13.1 全部常用切片

| 注解 | 自动配置 | 扫描/包含 | 典型搭配 |
| --- | --- | --- | --- |
| `@SpringBootTest` | 全部 | 全部 | 集成测试 |
| `@WebMvcTest` | Spring MVC、`MockMvc`、Jackson、`Validator` | `@Controller`、`@ControllerAdvice`、`@JsonComponent`、`Converter`、`Filter` | `@MockitoBean` 服务层 + `MockMvc` |
| `@WebFluxTest` | WebFlux、`WebTestClient` | `@Controller`、WebFlux 组件 | `WebTestClient` |
| `@DataJpaTest` | JPA/Hibernate、嵌入式 DB、`TestEntityManager`、事务回滚 | `@Entity`、Spring Data Repository | `@Sql`、`TestEntityManager` |
| `@JdbcTest` | `JdbcTemplate`、嵌入式 DB、事务回滚 | 无 JPA | `JdbcTemplate` |
| `@DataJdbcTest` | Spring Data JDBC、嵌入式 DB | Repository | — |
| `@DataR2dbcTest` | R2DBC、`R2dbcEntityTemplate` | — | — |
| `@DataMongoTest` / `@DataRedisTest` / `@DataElasticsearchTest` / `@DataLdapTest` / `@DataNeo4jTest` / `@DataCassandraTest` | 对应 NoSQL 客户端 | 对应 Repository | Flapdoodle/embedded 或容器 |
| `@JsonTest` | Jackson / Gson / Jsonb、`JacksonTester` | `@JsonComponent` | `JacksonTester<T>` |
| `@RestClientTest` | `RestTemplateBuilder` / `RestClient.Builder` + `MockRestServiceServer` | 指定客户端类 | `MockRestServiceServer` |
| `@WebServiceClientTest` | Spring Web Services | — | `MockWebServiceServer` |

配套自动配置注解：`@AutoConfigureMockMvc`、`@AutoConfigureWebTestClient`、`@AutoConfigureTestDatabase`、`@AutoConfigureMockRestServiceServer`、`@AutoConfigureJsonTesters`、`@AutoConfigureRestDocs`、`@AutoConfigureCache`、`@AutoConfigureObservability`、`@AutoConfigureDataJpa`、`@AutoConfigureJdbc` 等。切片本身已带其中一部分，需要「加一点」时用 `@AutoConfigureXxx` 增量开启。

`javap` 核对 `@WebMvcTest` 属性：`properties`、`value`/`controllers`、`useDefaultFilters`、`includeFilters`、`excludeFilters`、`excludeAutoConfiguration`。`@DataJpaTest` 属性：`properties`、`showSql`、`bootstrapMode`、`useDefaultFilters`、`includeFilters`、`excludeFilters`、`excludeAutoConfiguration`。

### 13.2 `@WebMvcTest` + `MockMvc`

```java
@WebMvcTest(UserController.class)
class WebMvcSliceTest {
    @Autowired MockMvc mockMvc;
    @Autowired ObjectMapper objectMapper;
    @MockitoBean UserService userService;      // 切片里没有 service，必须补

    @Test void getReturnsJsonDocument() throws Exception {
        when(userService.requireById(7L)).thenReturn(
                new User("Alice", "alice@example.com", 20,
                         Instant.parse("2026-01-01T00:00:00Z")));

        mockMvc.perform(get("/api/users/7").accept(MediaType.APPLICATION_JSON))
               .andExpect(status().isOk())
               .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_JSON))
               .andExpect(jsonPath("$.name").value("Alice"))
               .andExpect(jsonPath("$.age").value(20));
    }

    @Test void controllerAdviceMapsDomainExceptionTo404() throws Exception {
        when(userService.requireById(404L)).thenThrow(new UserNotFoundException("id=404"));
        mockMvc.perform(get("/api/users/404"))
               .andExpect(status().isNotFound())
               .andExpect(jsonPath("$.error").value("id=404"));
    }

    @Test void postCreatesUser() throws Exception {
        when(userService.register("Bob", "bob@example.com", 30))
                .thenReturn(new User("Bob", "bob@example.com", 30, Instant.now()));
        mockMvc.perform(post("/api/users")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(
                                new CreateUserRequest("Bob", "bob@example.com", 30))))
               .andExpect(status().isCreated())
               .andExpect(jsonPath("$.name").value("Bob"));
    }
}
```

`@WebMvcTest` 默认会包含 `@ControllerAdvice`，所以异常映射能被测到——这也是它比「只测 Controller 方法」更有价值的地方。`MockMvc` 常用方法：`perform()` → `andExpect()` → `andDo(print())` → `andReturn()`；断言器来自 `MockMvcResultMatchers`（`status`、`jsonPath`、`content`、`header`、`view`、`model`、`redirectedUrl`）。

### 13.3 `@DataJpaTest`：事务回滚是可验证的

```java
@DataJpaTest
@TestMethodOrder(MethodOrderer.OrderAnnotation.class)
class DataJpaSliceTest {
    @Autowired TestEntityManager entityManager;
    @Autowired UserRepository userRepository;

    @Test @Order(1) void insertIsVisibleInsideItsOwnTransaction() {
        User saved = entityManager.persistAndFlush(
                new User("Alice", "alice@example.com", 20, Instant.now()));
        assertThat(saved.getId()).isNotNull();
        assertThat(userRepository.findByEmail("alice@example.com")).isPresent();
        assertThat(userRepository.count()).isEqualTo(1);
    }

    @Test @Order(2) void previousTestWasRolledBackAutomatically() {
        assertThat(userRepository.count()).isZero();      // 上一个测试的数据没了
    }

    @Test @Order(4) @Sql("/sql/users.sql")
    void sqlScriptLoadsRowsInsideTheTestTransaction() {
        assertThat(userRepository.findByEmail("sql@example.com")).isPresent();
        assertThat(userRepository.countByAgeAtLeast(40)).isEqualTo(1);
    }
}
```

`TestEntityManager` 提供 `persistAndFlush` / `persistFlushFind` / `refresh` / `detach`，比直接用 `EntityManager` 更贴合测试场景。`@DataJpaTest` 默认 `@Transactional` + `@Rollback` + `@AutoConfigureTestDatabase(replace = ANY)`，即**换嵌入式库、每个方法回滚**。

### 13.4 其余四个切片

```java
// @JdbcTest —— 只有 JdbcTemplate，没有 JPA
@JdbcTest
class JdbcSliceTest {
    @Autowired JdbcTemplate jdbcTemplate;
    @Test void jdbcTemplateRoundTrip() {
        jdbcTemplate.execute("CREATE TABLE IF NOT EXISTS jdbc_sample (id INT PRIMARY KEY, label VARCHAR(64))");
        jdbcTemplate.update("INSERT INTO jdbc_sample (id, label) VALUES (?, ?)", 1, "one");
        assertThat(jdbcTemplate.queryForObject(
                "SELECT label FROM jdbc_sample WHERE id = ?", String.class, 1)).isEqualTo("one");
    }
}

// @JsonTest —— 序列化契约，不起 Web 容器
@JsonTest
class JsonSliceTest {
    @Autowired JacksonTester<UserDto> json;
    @Test void serializesToExpectedJson() throws IOException {
        assertThat(json.write(new UserDto(7L, "Alice", "alice@example.com", 20)))
                .isEqualToJson("{\"id\":7,\"name\":\"Alice\","
                             + "\"email\":\"alice@example.com\",\"age\":20}");
    }
    @Test void jsonPathStyleAssertions() throws IOException {
        var content = json.write(new UserDto(7L, "Alice", "a@b.com", 20));
        assertThat(content).extractingJsonPathStringValue("@.name").isEqualTo("Alice");
        assertThat(content).extractingJsonPathNumberValue("@.age").isEqualTo(20);
    }
}

// @RestClientTest —— 真实 RestTemplate，假的服务端
@RestClientTest(QuoteClient.class)
class RestClientSliceTest {
    @Autowired QuoteClient quoteClient;
    @Autowired MockRestServiceServer server;
    @Test void fetchesQuoteFromMockServer() {
        server.expect(requestTo("https://api.example.com/quote/JAVA"))
              .andRespond(withSuccess("42.5", MediaType.TEXT_PLAIN));
        assertThat(quoteClient.fetchQuote("JAVA")).isEqualTo("42.5");
        server.verify();                         // 别忘了验证请求真的发出去了
    }
}

// @RecordApplicationEvents / OutputCaptureExtension
@SpringBootTest @RecordApplicationEvents
class ApplicationEventsTest {
    @Autowired ApplicationEventPublisher publisher;
    @Autowired ApplicationEvents events;
    record DemoEvent(String message) {}
    @Test void publishedEventsAreRecorded() {
        publisher.publishEvent(new DemoEvent("ping-from-junit"));
        assertThat(events.stream(DemoEvent.class))
                .anyMatch(e -> "ping-from-junit".equals(e.message()));
    }
}

@ExtendWith(OutputCaptureExtension.class)
class OutputCaptureTest {
    @Test void capturesStdout(CapturedOutput output) {
        System.out.println("captured-stdout-junit-demo");
        assertThat(output).contains("captured-stdout-junit-demo");
    }
}
```

---

## 14. Bean 覆盖、测试配置与属性注入

### 14.1 覆盖一个 Bean 的四种写法

| 写法 | 适用 | 备注 |
| --- | --- | --- |
| `@MockitoBean` | Boot 3.4+ / Framework 6.2+，**推荐** | 按类型或 `name` 替换，参与上下文缓存 key |
| `@MockitoSpyBean` | 同上，需要保留真实行为 | spy 而非 mock |
| `@MockBean` / `@SpyBean` | Boot ≤ 3.3 | **已弃用**，新代码不要再用 |
| `@TestConfiguration` + `@Import` + `@Primary` | 想提供真实替身（Fake/Stub）、或覆盖多个 Bean | 内部类 static `@TestConfiguration` 不会被主应用自动扫到 |

```java
@SpringBootTest
class WithFakeClockTest {
    @TestConfiguration
    static class FixedClockConfig {
        @Bean @Primary
        Clock fixedClock() {
            return Clock.fixed(Instant.parse("2026-01-01T00:00:00Z"), ZoneOffset.UTC);
        }
    }
    // 用 @Import(FixedClockConfig.class) 引入；或用 @MockitoBean 更简单
}
```

`@MockitoBean` 的 `reset` 默认是 `MockReset.AFTER`（每个测试方法后重置 stub），这正是「测试之间 mock 不串台」的保障；改成 `NONE` 要自己承担状态泄漏风险。

### 14.2 `@TestPropertySource` 与 `@Sql`

`javap` 核对的属性：

```java
// @TestPropertySource
String[] value();                 // = locations 的别名
String[] locations();             // classpath:/xxx.properties
boolean inheritLocations();
String[] properties();            // 内联 "key=value"
boolean inheritProperties();
String encoding();
Class<? extends PropertySourceFactory> factory();   // 自定义格式，如 yaml

// @Sql
String[] value();                 // = scripts
String[] scripts();
String[] statements();            // 直接写 SQL
Sql.ExecutionPhase executionPhase();   // BEFORE_TEST_METHOD / AFTER_TEST_METHOD
SqlConfig config();               // 事务模式、错误模式、分隔符、注释前缀
```

`@SqlGroup` 用于组合多个 `@Sql`（可重复注解也可以直接写多个 `@Sql`）。`@SqlConfig` 里最常被忽略的是 `transactionMode`：默认 `INFERRED`（跟着测试事务走），设成 `ISOLATED` 会用独立事务提交，适合准备「基础数据」。

---

## 15. 数据层、事务与 Testcontainers

### 15.1 事务注解

| 注解 | 作用 |
| --- | --- |
| `@Transactional`（测试类/方法） | Spring TestContext 开启事务，**默认结束后回滚** |
| `@Rollback(true/false)` | 显式控制回滚（默认 true） |
| `@Commit` | 等价于 `@Rollback(false)` |
| `@Sql` / `@SqlGroup` / `@SqlConfig` | 脚本准备与清理 |

**注意**：`@Transactional` 只在**由 Spring 管理的事务**里有效；`@WebMvcTest` 因不加载事务管理器而无此行为。另外，被测代码里若有 `REQUIRES_NEW` 或异步线程写入，回滚不会覆盖它们——这是「测试数据库越来越脏」的常见原因。

### 15.2 嵌入式库 vs 真实库

| | H2 / HSQL / Derby | Testcontainers |
| --- | --- | --- |
| 速度 | 快（毫秒级） | 慢（首次拉镜像） |
| 方言一致性 | 与 MySQL/PG 有差异（JSON、窗口函数、大小写） | 100% 真实 |
| 适合 | Repository 查询逻辑、CRUD、事务回滚 | 迁移脚本、方言特性、约束、锁、隔离级别 |
| 配置 | `@AutoConfigureTestDatabase(replace = ANY)` | `@ServiceConnection` 或 `@DynamicPropertySource` |

### 15.3 Testcontainers（讲解，本工程未运行）

```java
@Testcontainers
@SpringBootTest
class PostgresIntegrationTest {

    @Container
    @ServiceConnection                       // Boot 3.1+ 自动推导 datasource 配置
    static PostgreSQLContainer<?> postgres = new PostgreSQLContainer<>("postgres:16-alpine");

    @Autowired UserRepository repository;
    @Test void findsByEmail() { /* 真实 PG 语义 */ }
}
```

不用 `@ServiceConnection` 时，用 `@DynamicPropertySource` 手动映射：

```java
@DynamicPropertySource
static void datasourceProps(DynamicPropertyRegistry r) {
    r.add("spring.datasource.url", postgres::getJdbcUrl);
    r.add("spring.datasource.username", postgres::getUsername);
    r.add("spring.datasource.password", postgres::getPassword);
}
```

> **诚实声明**：本工程没有 Docker 依赖，Testcontainers 代码仅作为官方 API 形态示例，**不计入 142 个已运行用例**。要保证「所有代码都验证过」，就不要把未运行的代码写进已验证清单。

---

## 16. 工程实践、CI 与反模式

### 16.1 用 `@Tag` 把测试分层

```java
@Tag("unit")     class CalculatorTest { ... }
@Tag("slice")    class WebMvcSliceTest { ... }
@Tag("integration") class HttpIntegrationTest { ... }
```

Surefire 侧：

```xml
<plugin>
  <artifactId>maven-surefire-plugin</artifactId>
  <configuration>
    <excludedGroups>integration</excludedGroups>   <!-- 单元/切片默认跑 -->
  </configuration>
</plugin>
```

再用 `maven-failsafe-plugin` 跑 `*IT.java`（`integration-test` / `verify` 阶段），职责分离：Surefire 失败立刻停，Failsafe 允许在 `post-integration-test` 里收容器。

### 16.2 覆盖率与质量门禁

```xml
<plugin>
  <groupId>org.jacoco</groupId>
  <artifactId>jacoco-maven-plugin</artifactId>
  <version>0.8.13</version>
  <executions>
    <execution><goals><goal>prepare-agent</goal></goals></execution>
    <execution><id>report</id><phase>test</phase><goals><goal>report</goal></goals></execution>
  </executions>
</plugin>
```

覆盖率是**发现没测到的分支**的工具，不是目标。行覆盖率 90% 但断言只有 `assertNotNull` 的测试毫无价值；建议配合变异测试（Pitest）看「断言是否真的能杀死突变」。

### 16.3 反模式清单

| 反模式 | 后果 | 替代 |
| --- | --- | --- |
| `Thread.sleep(1000)` 等异步 | 慢且偶发失败 | Awaitility（starter-test 已带）、`CompletableFuture`、 CountDownLatch |
| 测试之间共享可变静态字段 | 顺序依赖、并行即崩 | 每测试独立 fixture，`@BeforeEach` 重建 |
| 依赖 `@Order` 传递数据 | 单测变集成，改顺序就挂 | 每个测试自己准备数据 |
| 断言 `assertNotNull(result)` 了事 | 假绿 | 断言具体字段与边界 |
| 在 `@SpringBootTest` 里测纯计算 | 每个用例都加载上下文，构建变慢 | 纯 JUnit + Mockito |
| 大量不同 `properties` 的 `@SpringBootTest` | 上下文缓存爆炸，内存飙升 | 统一配置，或改用切片 |
| 用 `@MockitoBean` 覆盖一切 | 测试只验证 mock，不验证装配 | 只对外部依赖 mock |
| 把 `@Disabled` 当长期修复手段 | 测试永久腐烂 | 修代码或删除，最多配 issue 链接 + 到期复查 |
| 参数化测试不写 `name` | 失败时不知道是哪行数据 | `name = "[{index}] {0} -> {1}"` |
| 不看 `Tests run` 汇总，只看 BUILD SUCCESS | 0 用例也「绿」 | 加 `allowZeroInvocations=false`、CI 校验用例数下限 |

### 16.4 一条可落地的 CI 规则

```bash
mvn -B clean test | tee build.log
grep -q "BUILD SUCCESS" build.log || exit 1
# 防止「0 tests」假绿：解析 surefire XML 的 <testcase> 数量并设下限
python -c "
import glob,re,sys
n=sum(len(re.findall(r'<testcase\b',open(p,encoding='utf-8',errors='replace').read()))
      for p in glob.glob('**/target/surefire-reports/TEST-*.xml',recursive=True))
print('testcase count =',n)
sys.exit(0 if n >= 100 else 1)
"
```

---

## 17. 常用注解及参数速查表

> 下表的参数名与类型来自对 `junit-jupiter-api-5.12.2.jar`、`junit-jupiter-params-5.12.2.jar`、`junit-platform-suite-api-1.12.2.jar`、`spring-boot-test-3.5.16.jar`、`spring-boot-test-autoconfigure-3.5.16.jar`、`spring-test-6.2.19.jar` 的 `javap` 实测，不是凭记忆整理。

### 表 A · JUnit Jupiter 核心注解

| 注解 | 可用位置 | 参数（含默认值） | 作用 |
| --- | --- | --- | --- |
| `@Test` | 方法、注解类型（可作元注解） | 无 | 标记测试；支持 `TestInfo`/`TestReporter` 等参数注入 |
| `@ParameterizedTest` | 方法、注解类型 | `name`（默认 `[{index}] {argumentsWithNames}`）、`autoCloseArguments=false`、`allowZeroInvocations=false`、`argumentCountValidation`（`DEFAULT`） | 参数化容器 |
| `@RepeatedTest` | 方法、注解类型 | `value`（次数）、`name`（`repetition {currentRepetition} of {totalRepetitions}`）、`failureThreshold`（`Integer.MAX_VALUE`） | 重复执行 |
| `@TestFactory` | 方法 | 无 | 返回动态测试集合 |
| `@TestTemplate` | 方法 | 无 | 由 provider 展开 |
| `@BeforeAll` / `@AfterAll` | 方法 | 无 | 容器级前后（PER_METHOD 下须 static） |
| `@BeforeEach` / `@AfterEach` | 方法 | 无 | 每测试前后 |
| `@Nested` | 非静态内部类 | 无 | 嵌套测试，继承外层扩展 |
| `@DisplayName` | 类、方法 | `value` | 自定义显示名 |
| `@DisplayNameGeneration` | 类 | `value`（`DisplayNameGenerator` 实现，常用 `ReplaceUnderscores`） | 显示名生成策略 |
| `@TestInstance` | 类 | `value`（`PER_METHOD` 默认 / `PER_CLASS`） | 实例生命周期 |
| `@TestMethodOrder` | 类 | `value`（`MethodOrderer` 实现） | 方法顺序 |
| `@Order` | 方法 | `value`（int） | 配合 `OrderAnnotation` |
| `@Tag` | 类、方法、注解类型 | `value`（遵循命名规范） | 分组过滤 |
| `@Tags` | 类、方法 | `value`（`@Tag[]`） | 多标签（可重复写 `@Tag` 代替） |
| `@Disabled` | 类、方法 | `value`（理由） | 跳过，计入 skipped |
| `@Timeout` | 类、方法、注解类型 | `value`、`unit`（`SECONDS`）、`threadMode`（`SAME_THREAD`/`SEPARATE_THREAD`/`INFERRED`） | 超时 |
| `@TempDir` | 字段、参数 | `factory`（`TempDirFactory`）、`cleanup`（`ALWAYS`/`ON_SUCCESS`/`NEVER`） | 临时目录 |
| `@ExtendWith` | 类、方法、注解类型 | `value`（`Class<? extends Extension>...`） | 声明式注册扩展 |
| `@RegisterExtension` | 静态/实例字段 | 无（字段值即扩展实例） | 编程式注册扩展 |

**内置可注入参数**（`ParameterResolver` 提供，参数化测试里须放最后）：`TestInfo`、`TestReporter`、`RepetitionInfo`、`TestWatcher`（扩展侧）、`ArgumentsAccessor`、`@TempDir Path/File`。

### 表 B · 参数化数据源注解及参数

| 注解 | 参数 |
| --- | --- |
| `@ValueSource` | `shorts` `bytes` `ints` `longs` `floats` `doubles` `chars` `booleans` `strings` `classes` |
| `@NullSource` / `@EmptySource` / `@NullAndEmptySource` | 无 |
| `@EnumSource` | `value`（枚举类）、`names`、`from`、`to`、`mode`（`INCLUDE`/`EXCLUDE`/`MATCH_ALL`/`MATCH_NONE`） |
| `@CsvSource` | `value`、`textBlock`、`useHeadersInDisplayName`、`quoteCharacter`、`delimiter`、`delimiterString`、`emptyValue`、`nullValues`、`maxCharsPerColumn`、`ignoreLeadingAndTrailingWhitespace` |
| `@CsvFileSource` | `resources`、`files`、`encoding`、`lineSeparator`、`numLinesToSkip`、`useHeadersInDisplayName`、`quoteCharacter`、`delimiter`、`delimiterString`、`emptyValue`、`nullValues`、`maxCharsPerColumn`、`ignoreLeadingAndTrailingWhitespace` |
| `@MethodSource` | `value`（静态工厂方法名数组，留空则同名） |
| `@FieldSource` | `value`（静态字段名数组） |
| `@ArgumentsSource` | `value`（`ArgumentsProvider` 实现类） |
| `@ConvertWith` | `value`（`ArgumentConverter` 实现） |
| `@JavaTimeConversionPattern` | `value`（如 `yyyy-MM-dd`） |
| `@AggregateWith` | `value`（`ArgumentsAggregator` 实现） |
| `@ParameterizedTest.name` 占位符 | `{index}` `{displayName}` `{arguments}` `{argumentsWithNames}` `{0}` `{1}` … |
| `@RepeatedTest.name` 占位符 | `{displayName}` `{currentRepetition}` `{totalRepetitions}` |

### 表 C · 条件执行注解及参数

| 注解 | 参数 |
| --- | --- |
| `@EnabledOnOs` / `@DisabledOnOs` | `value`（`OS[]`）、`architectures`（`String[]`）、`disabledReason` |
| `@EnabledOnJre` / `@DisabledOnJre` | `value`（`JRE[]`）、`versions`（`String[]`）、`disabledReason` |
| `@EnabledForJreRange` / `@DisabledForJreRange` | `min` `max`（`JRE`）、`minVersion` `maxVersion`（`String`）、`disabledReason` |
| `@EnabledIfSystemProperty` / `@DisabledIfSystemProperty` | `named`、`matches`（正则）、`disabledReason` |
| `@EnabledIfEnvironmentVariable` / `@DisabledIfEnvironmentVariable` | `named`、`matches`、`disabledReason` |
| `@EnabledIf` / `@DisabledIf` | `value`（条件方法名） |
| `@EnabledInNativeImage` / `@DisabledInNativeImage` | `disabledReason` |
| `@Isolated` | 无（独占执行，非条件注解） |

### 表 D · 扩展、并行与 Suite 注解

| 注解 | 参数 / 说明 |
| --- | --- |
| `@ExtendWith` | `value`：`Extension` 类数组；实现类级注册才能收到 `BeforeAllCallback` |
| `@RegisterExtension` | 静态字段 = 类级；实例字段 = 方法级 |
| `@Execution` | `value`：`SAME_THREAD` / `CONCURRENT` / `DEFAULT` |
| `@ResourceLock` | `value`（资源名）、`mode`（`READ`/`READ_WRITE`）、`target`（`SELF`/`CHILDREN`）、`providers`（`ResourceLocksProvider[]`） |
| `@Isolated` | 独占全部资源 |
| `@Suite` | 无参数，标记聚合类 |
| `@SuiteDisplayName` | `value` |
| `@SelectClasses` / `@SelectMethods` | `value`：类数组 / `方法引用字符串数组` |
| `@SelectPackages` | `value`：包名数组 |
| `@SelectClasspathRoots` / `@SelectModules` / `@SelectDirectories` / `@SelectFile` / `@SelectUris` | `value`：路径集合 |
| `@IncludeClassNamePatterns` / `@ExcludeClassNamePatterns` | `value`：正则数组 |
| `@IncludePackages` / `@ExcludePackages` | `value`：包名数组 |
| `@IncludeTags` / `@ExcludeTags` | `value`：标签数组 |
| `@IncludeEngines` / `@ExcludeEngines` | `value`：引擎 id 数组 |
| `@UseTechnicalNames` | 无参数 |
| `@ConfigurationParameter` | `key`、`value`（可重复） |

### 表 E · Spring Boot / Spring Test 注解及参数

| 注解 | 参数（`javap` 实测） |
| --- | --- |
| `@SpringBootTest` | `value`/`properties`（`String[]`）、`args`（`String[]`）、`classes`（`Class<?>[]`）、`webEnvironment`（`MOCK`/`RANDOM_PORT`/`DEFINED_PORT`/`NONE`）、`useMainMethod`（`ALWAYS`/`NEVER`/`WHEN_AVAILABLE`） |
| `@WebMvcTest` | `value`/`controllers`（`Class<?>[]`）、`properties`、`useDefaultFilters`、`includeFilters`、`excludeFilters`、`excludeAutoConfiguration` |
| `@DataJpaTest` | `properties`、`showSql`、`bootstrapMode`、`useDefaultFilters`、`includeFilters`、`excludeFilters`、`excludeAutoConfiguration` |
| `@JdbcTest` / `@DataJdbcTest` / `@DataR2dbcTest` / `@DataMongoTest` / `@DataRedisTest` 等 | `properties`、`excludeAutoConfiguration`、`includeFilters`/`excludeFilters`（同族） |
| `@JsonTest` / `@RestClientTest` / `@WebFluxTest` | `value`/`properties`/`excludeAutoConfiguration` 等 |
| `@AutoConfigureTestDatabase` | `replace`（`ANY`/`AUTO_CONFIGURED`/`NONE`）、`connection`（`H2`/`HSQL`/`DERBY`/…） |
| `@AutoConfigureMockMvc` | `addFilters`、`printOnlyOnFailure`、`secure`、`webDriver` 等 |
| `@ActiveProfiles` | `value`（`String[]`）、`profiles`、`resolver`、`inheritProfiles`、`customizers` |
| `@TestPropertySource` | `value`/`locations`、`properties`、`inheritLocations`、`inheritProperties`、`encoding`、`factory` |
| `@DynamicPropertySource` | 修饰 `static void method(DynamicPropertyRegistry)`，无注解参数 |
| `@ContextConfiguration` | `classes`、`locations`、`initializers`、`inheritLocations`、`loader`、`name` 等 |
| `@DirtiesContext` | `methodMode`（`BEFORE_METHOD`/`AFTER_METHOD`）、`classMode`（`BEFORE_CLASS`/`BEFORE_EACH_TEST_METHOD`/`AFTER_EACH_TEST_METHOD`/`AFTER_CLASS`）、`hierarchyMode`（`CURRENT`/`EXHAUSTIVE`） |
| `@Sql` | `value`/`scripts`、`statements`、`executionPhase`（`BEFORE_TEST_METHOD`/`AFTER_TEST_METHOD`）、`config`（`@SqlConfig`） |
| `@SqlConfig` | `dataSource`、`transactionManager`、`transactionMode`、`encoding`、`separator`、`commentPrefix`、`blockCommentStartDelimiter`、`errorMode` |
| `@SqlGroup` | `value`（`@Sql[]`） |
| `@Transactional` / `@Rollback` / `@Commit` | `Rollback(value=true)`；`@Commit` = `@Rollback(false)` |
| `@RecordApplicationEvents` | 无参数（配合注入 `ApplicationEvents`） |
| `@MockitoBean` | `value`、`name`、`types`、`contextName`、`extraInterfaces`、`answers`、`serializable`、`reset`（`MockReset.AFTER`/`BEFORE`/`NONE`）、`enforceOverride` |
| `@MockitoSpyBean` | 同 `@MockitoBean` |
| `@MockBean` / `@SpyBean` | **Boot 3.4 起弃用**，见 14.1 |
| `@TestConfiguration` | 组合 `@Configuration`，`proxyBeanMethods` 等 |
| `@LocalServerPort` | 注入 `RANDOM_PORT` 实际端口 |
| `@TestComponent` / `@TestConfiguration` | 不被主应用组件扫描自动发现 |
| `@ServiceConnection` | `name`、`type`（Testcontainers 自动配置推导） |
| `@Testcontainers` | `disabledWithoutDocker` |

### 表 F · Mockito 注解及参数

| 注解 | 参数 |
| --- | --- |
| `@ExtendWith(MockitoExtension.class)` | 启用 Mockito 集成，默认 `STRICT_STUBS` |
| `@Mock` | `name`、`answer`（`Answers`）、`stubOnly`、`serializable`、`extraInterfaces`、`withoutAnnotations`、`lenient` |
| `@Spy` | `name`、`extraInterfaces` |
| `@InjectMocks` | 无（构造器/字段/setter 注入） |
| `@Captor` | 无（`ArgumentCaptor<T>` 字段） |
| `@MockitoSettings` | `strictness`（`STRICT_STUBS`/`LENIENT`/`WARN`） |
| `@DoNotMock` | 标记不允许被 mock 的类型（自定义） |

常用静态方法：`mock()` / `spy()` / `when()` / `given()` / `willReturn()` / `then()` / `verify()` / `verifyNoMoreInteractions()` / `never()` / `times()` / `any()` / `anyString()` / `eq()` / `doReturn()` / `doThrow()` / `ArgumentCaptor.forClass()` / `BDDMockito`。

### 表 G · 断言 / 假设方法速查

| 类别 | 方法 |
| --- | --- |
| 相等/同一 | `assertEquals` `assertNotEquals` `assertSame` `assertNotSame` |
| 布尔/空 | `assertTrue` `assertFalse` `assertNull` `assertNotNull` |
| 集合/文本 | `assertArrayEquals` `assertIterableEquals` `assertLinesMatch` |
| 分组 | `assertAll` |
| 异常 | `assertThrows` `assertThrowsExactly` `assertDoesNotThrow` |
| 超时 | `assertTimeout` `assertTimeoutPreemptively` |
| 类型 | `assertInstanceOf` |
| 失败 | `fail` |
| 假设 | `assumeTrue` `assumeFalse` `assumingThat` `Assumptions.abort` |
| AssertJ 常用 | `assertThat` `assertThatThrownBy` `assertThatCode` `isEqualTo` `hasSize` `contains` `extracting` `hasMessageContaining` `isPresent` `isZero` |

### 表 H · `junit-platform.properties` 配置参数

| 参数 | 说明 / 常用值 |
| --- | --- |
| `junit.jupiter.execution.parallel.enabled` | `false`（默认）/ `true` |
| `junit.jupiter.execution.parallel.mode.default` | `same_thread` / `concurrent` |
| `junit.jupiter.execution.parallel.mode.classes.default` | `same_thread` / `concurrent` |
| `junit.jupiter.execution.parallel.config.strategy` | `fixed` / `dynamic` / `custom` |
| `junit.jupiter.execution.parallel.config.fixed.parallelism` | 整数 |
| `junit.jupiter.execution.parallel.config.fixed.max-pool-size` | 整数 |
| `junit.jupiter.execution.parallel.config.fixed.saturate` | `true` / `false` |
| `junit.jupiter.execution.parallel.config.dynamic.factor` | 小数（默认 1） |
| `junit.jupiter.testinstance.lifecycle.default` | `per_method` / `per_class` |
| `junit.jupiter.displayname.generator.default` | `DisplayNameGenerator$Standard` 等全限定名 |
| `junit.jupiter.testmethod.order.default` | `MethodOrderer` 全限定名 |
| `junit.jupiter.testmethod.order.random.seed` | `Random` 顺序器的种子 |
| `junit.jupiter.conditions.deactivate` | 通配表达式，停用指定 `ExecutionCondition` |
| `junit.jupiter.execution.timeout.default` | 全局超时，如 `5s` |
| `junit.jupiter.execution.timeout.testable.method.default` | 方法级默认超时 |
| `junit.jupiter.params.displayname.default` | 参数化显示名模板 |
| `junit.jupiter.tempdir.cleanup.mode.default` | `always` / `on_success` / `never` |
| `junit.platform.reporting.open.xml.enabled` | 输出 JUnit Platform 原生 XML |

---

## 18. 完整命令清单

> 本节把编译与跑通的全部命令收拢成一份清单，逐条可复制。所有命令在 **Windows 11 Git Bash（JDK 21.0.2 / Maven 3.6.3）** 上真实执行过；Linux 上把 `mvn.cmd` 换成 `mvn` 即可。脚本变量：`MVN="D:/Programs/apache-maven-3.6.3/bin/mvn.cmd"`，`JDK="D:/Programs/Java/jdk-21/bin"`。

### 18.1 环境自检

```bash
java -version
javac -version
echo "JAVA_HOME=$JAVA_HOME"
MVN="D:/Programs/apache-maven-3.6.3/bin/mvn.cmd"
"$MVN" -v
```

### 18.2 核对真实版本（不靠记忆）

```bash
R="D:/maven/repo"
"$JDK/javap.exe" -cp "$R/org/junit/jupiter/junit-jupiter-api/5.12.2/junit-jupiter-api-5.12.2.jar" \
    org.junit.jupiter.api.Timeout
"$JDK/javap.exe" -cp "$R/org/springframework/boot/spring-boot-test/3.5.16/spring-boot-test-3.5.16.jar" \
    org.springframework.boot.test.context.SpringBootTest
"$MVN" -B -f junit-demo/pom.xml dependency:tree -Dincludes=org.junit.*,org.mockito.*,org.assertj:assertj-core
```

### 18.3 编译（不执行测试）

```bash
"$MVN" -B -f junit-demo/pom.xml test-compile
# 期望：Compiling 13 source files / Compiling 23 source files / BUILD SUCCESS
```

### 18.4 全量测试（主验证命令）

```bash
cd junit-demo
"$MVN" -B -Dstyle.color=never test 2>&1 | tee verify.log
echo "MVN_EXIT=${PIPESTATUS[0]}"
```

期望：

```text
[WARNING] Tests run: 142, Failures: 0, Errors: 0, Skipped: 1
[INFO] BUILD SUCCESS
```

### 18.5 定向执行

```bash
# 单个测试类
"$MVN" -B -f junit-demo/pom.xml -Dtest=ParameterizedSourcesTest test
# 单个方法
"$MVN" -B -f junit-demo/pom.xml -Dtest='WebMvcSliceTest#getReturnsJsonDocument' test
# 多个类
"$MVN" -B -f junit-demo/pom.xml -Dtest='AssertionsTest,AssumptionsTest' test
# 按 Tag
"$MVN" -B -f junit-demo/pom.xml -Dgroups=core test
# 排除集成测试
"$MVN" -B -f junit-demo/pom.xml -DexcludedGroups=integration test
# 失败后只重跑失败用例
"$MVN" -B -f junit-demo/pom.xml -Dsurefire.rerunFailingTestsCount=2 test
```

### 18.6 报告与逐用例计数复核（关键）

```bash
cd junit-demo
ls target/surefire-reports/TEST-*.xml | wc -l
# 逐用例统计：不受 Surefire 容器 tests=0 影响
python -c "
import glob,re
t=s=f=e=0
for p in glob.glob('target/surefire-reports/TEST-*.xml'):
    x=open(p,encoding='utf-8',errors='replace').read()
    t+=len(re.findall(r'<testcase\b',x)); s+=len(re.findall(r'<skipped\b',x))
    f+=len(re.findall(r'<failure\b',x)); e+=len(re.findall(r'<error\b',x))
print('testcase=%d skipped=%d failures=%d errors=%d'%(t,s,f,e))
"
# 期望：testcase=142 skipped=1 failures=0 errors=0
grep -rn "<skipped" target/surefire-reports/     # 确认唯一的 skipped 来自 @Disabled 演示
```

### 18.7 清理后完整复现

```bash
cd junit-demo
"$MVN" -B clean test 2>&1 | tee clean-verify.log
echo "MVN_EXIT=${PIPESTATUS[0]}"
```

### 18.8 判据表

| 检查 | 期望 |
| --- | --- |
| `MVN_EXIT` | `0` |
| 主代码编译 | 13 个源文件 |
| 测试代码编译 | 23 个源文件（22 个测试类 + 1 个扩展） |
| `Tests run` | 142，Failures 0，Errors 0，Skipped 1 |
| XML `<testcase>` 总数 | 142 |
| `BUILD SUCCESS` | 出现 |
| 上下文加载 | Spring Boot 3.5.16 / H2 2.3.232 / Hibernate 6.6.53 正常启动 |
| 真实 HTTP | `RANDOM_PORT` 上 `health` 返回 200，未知用户返回 404 |

---

## 19. 实测结果、证据与过程中修复的真实问题

### 19.1 最终结果

```text
[INFO] Results:
[WARNING] Tests run: 142, Failures: 0, Errors: 0, Skipped: 1
[INFO] BUILD SUCCESS
```

按 `<testcase>` 复核：`testcase=142 skipped=1 failures=0 errors=0`，与汇总完全一致。唯一 skipped 是 `LifecycleTest.intentionallyDisabled`（`@Disabled` 演示），`grep -rn "<skipped"` 也只命中这一个 XML。

### 19.2 各测试类用例数

| 测试类 | 用例数 | 测试类 | 用例数 |
| --- | --- | --- | --- |
| `ParameterizedSourcesTest` | 56 | `SpringBootContextTest` | 4 |
| `DynamicRepeatTimeoutTest` | 16 | `WebMvcSliceTest` | 4 |
| `ConditionalTest` | 9 | `DataJpaSliceTest` | 4 |
| `AssertionsTest` | 7 | `JsonSliceTest` | 3 |
| `TemplateAndParallelTest` | 6 | `ContextLifecycleTest` | 3 |
| `LifecycleTest` | 6（1 skipped） | `AssumptionsTest` | 3 |
| `ExtensionShowcaseTest` | 5 | `HttpIntegrationTest` | 2 |
| `MockitoShowcaseTest` | 5 | `OutputCaptureTest` | 2 |
| `SuiteDemoTest` | 2 | `ApplicationEventsTest` | 1 |
| `SuiteAlphaTest` / `SuiteBetaTest` | 2 | `JdbcSliceTest` / `RestClientSliceTest` | 2 |

### 19.3 构建过程中真实遇到并修复的 4 个问题

**① 扩展接口签名写错（编译失败）。** 最初按网上常见写法把 `InvocationInterceptor.interceptTestMethod` 写成泛型 `<T> T interceptTestMethod(Invocation<T>, ...)`，并 `import org.junit.jupiter.api.extension.Invocation`。5.12.2 的真实签名是：

```text
public default void interceptTestMethod(
    InvocationInterceptor$Invocation<java.lang.Void>,
    ReflectiveInvocationContext<Method>, ExtensionContext) throws Throwable
```

`Invocation` 是 `InvocationInterceptor` 的**嵌套接口**，且返回 `void`。用 `javap` 核对后改成 `InvocationInterceptor.Invocation<Void>` + `invocation.proceed()` 才编译通过。

**② `MockitoSettings` 包路径写错（编译失败）。** 它不在 `org.mockito` 而在 `org.mockito.junit.jupiter`（`mockito-junit-jupiter` jar 内）。同样由 `jar tf` 确认。

**③ `BeforeAllCallback` 不触发（测试失败）。** 只在方法上使用组合注解 `@SmokeTest`（内含 `@ExtendWith(TraceExtension.class)`）时，`EVENTS.contains("beforeAll")` 为 false。原因是方法级扩展注册时点晚于类级回调。修复：类级再注册一次。

**④ 类级注解引用自身嵌套类（编译失败）。** 进一步把 `@ExtendWith(TraceExtension.class)` 提到类上、而 `TraceExtension` 仍是该类的嵌套类时，`javac` 报「找不到符号 类 TraceExtension」。修复：把扩展拆到独立编译单元 `jupiter/support/TraceExtension.java`。

> 这四个问题都没有靠「改断言让测试通过」来回避：① ② 用 `javap`/`jar tf` 查真实 API，③ ④ 调整注册方式让扩展回调真实生效。只有这样才能说「所有代码都验证过」。

### 19.4 两个工具层面的真实现象（不是代码缺陷）

**⑤ Surefire 对容器类写 `tests="0"`。** `LifecycleTest`（含 `@Nested`）、`TemplateAndParallelTest`（含 `@Nested` + `@TestTemplate`）、`SuiteDemoTest`（Suite 容器）三个 XML 的 `<testsuite tests="0">`，但 `<testcase>` 元素齐全。这是 Surefire 3.5.4 对容器节点的统计方式，**不代表用例没跑**。判断依据应是 `Tests run` 汇总或数 `<testcase>`（见 18.6）。

**⑥ `@Suite` 与 Surefire 重复执行。** 见 9.3 日志片段：`SuiteAlphaTest`/`SuiteBetaTest` 各执行两次。本工程把它作为可观察现象保留，并在 README 中明确标注生产规避方式。

---

## 20. 常见坑与排错速查

| 现象 | 最可能原因 | 排查动作 |
| --- | --- | --- |
| `Tests run: 0` / 没有测试被发现 | Surefire < 2.22；`junit-vintage` 与 Jupiter 混用；测试类/方法不是包级可见 | `mvn -X test` 看 provider；确认 `maven-surefire-plugin ≥ 3.x`；检查 `*Test.java` 命名 |
| 参数化测试 0 个 invocation | `@CsvFileSource` 路径错、Source 注解未导包 | 设 `allowZeroInvocations=false`（默认）；用 `@MethodSource` 打印数据量 |
| `@BeforeAll` 报「must be static」 | 默认 `PER_METHOD` | 加 `@TestInstance(PER_CLASS)` 或改成 static |
| 扩展的 `beforeAll` 不执行 | 扩展注册在方法上 | 注册到类级或 `static @RegisterExtension` |
| `@Autowired` 为 null | 忘了 `@SpringBootTest`/切片注解；手写了 `new` | 确认 `SpringExtension` 由元注解带入 |
| `@WebMvcTest` 报 `NoSuchBeanDefinition: UserService` | 切片不扫描 `@Service` | 加 `@MockitoBean UserService` |
| `@DataJpaTest` 连到真实库 | `@AutoConfigureTestDatabase(replace=NONE)` | 去掉或设 `ANY` |
| 测试之间数据串台 | 被测代码用了 `REQUIRES_NEW` / 异步写入 | 检查事务传播；用 `@Sql` 清理或独立事务 |
| 上下文越跑越多、内存涨 | 每个类不同的 `properties`/`@MockitoBean` 组合 | 统一注解组合；用 `ContextCache` 统计 |
| 并行后偶发失败 | 共享 `ApplicationContext` / `System.setProperty` / 静态状态 | 关并行；加 `@ResourceLock(Resources.SYSTEM_PROPERTIES)`；`@Isolated` |
| `assertTimeoutPreemptively` 里拿不到 Spring Bean | 断言在独立线程执行 | 改用 `assertTimeout` 或 `@Timeout(threadMode=...)` |
| Mockito `UnnecessaryStubbingException` | `STRICT_STUBS` 检测到未使用 stub | 删 stub；确需放宽用 `@MockitoSettings(LENIENT)` |
| `when(spy.method())` 触发真实方法 | spy 的 when 会先调用真实实现 | 改 `doReturn().when(spy).method()` |
| `@Disabled` 悄悄变多 | 条件注解在 CI 上全部不启用 | 打印 `Environment`/`System.getenv`；用 `junit.jupiter.conditions.deactivate` 强制跑 |
| 报告 `tests="0"` 但汇总有数 | 容器类统计行为（19.4 ⑤） | 数 `<testcase>` |
| `@MockBean` 编译告警 | Boot 3.4+ 弃用 | 换 `@MockitoBean` |

---

## 附录 A · 完整工程文件清单

```text
junit-demo/
├── pom.xml
├── README.md
├── src/main/resources/application.yml
├── src/main/java/com/example/junit/
│   ├── JunitDemoApplication.java
│   ├── basic/Calculator.java, TextTools.java
│   ├── domain/User.java
│   ├── repo/UserRepository.java
│   ├── service/UserService.java, UserNotFoundException.java
│   ├── web/UserController.java, ApiExceptionHandler.java,
│   │   UserDto.java, CreateUserRequest.java, ApiError.java
│   └── client/QuoteClient.java
└── src/test/
    ├── resources/junit-platform.properties, application-test.yml,
    │   users.csv, sql/users.sql
    └── java/com/example/junit/
        ├── jupiter/  LifecycleTest, AssertionsTest, AssumptionsTest,
        │   ParameterizedSourcesTest, DynamicRepeatTimeoutTest,
        │   ConditionalTest, ExtensionShowcaseTest,
        │   TemplateAndParallelTest, SuiteDemoTest,
        │   support/TraceExtension
        ├── mockito/  MockitoShowcaseTest
        ├── springboot/ SpringBootContextTest, ContextLifecycleTest,
        │   ApplicationEventsTest, OutputCaptureTest, WebMvcSliceTest,
        │   DataJpaSliceTest, JdbcSliceTest, JsonSliceTest,
        │   RestClientSliceTest, HttpIntegrationTest
        └── suiteonly/ SuiteAlphaTest, SuiteBetaTest
```

原始验证输出：`docs/verification/junit-build-final.txt`（全量 `mvn -B test` 日志）、`docs/verification/junit-test-summary.txt`（汇总与逐用例复核）。

## 附录 B · 版本兼容矩阵

| 组件 | 本文实测 | 说明 |
| --- | --- | --- |
| JDK | 21.0.2 | `@MockitoBean` 需要 Spring Framework 6.2（Java 17+） |
| Maven | 3.6.3 | Spring Boot 3.5.x 要求 Maven ≥ 3.6.3 |
| Spring Boot | 3.5.16 | 对应 Spring Framework 6.2.19 |
| Spring Cloud / Alibaba | 本文不涉及 | 微服务测试另需 `@SpringBootTest` + `@AutoConfigureMockMvc` 组合 |
| JUnit Jupiter | 5.12.2 | 由 Boot BOM 管理；`@FieldSource` 需 ≥ 5.11 |
| JUnit Platform | 1.12.2 | Suite 引擎必须同版本 |
| Mockito | 5.17.0 | `MockitoExtension` 默认 `STRICT_STUBS` |
| AssertJ | 3.27.7 | — |
| H2 | 2.3.232 | 由 Boot BOM 管理 |
| Hibernate | 6.6.53.Final | `ddl-auto=create-drop` |
| Surefire | 3.5.4 | ≥ 2.22 才有 JUnit Platform provider |
| Spring Boot 3.4 分水岭 | — | `@MockBean`/`@SpyBean` 弃用，`@MockitoBean`/`@MockitoSpyBean` 上位 |
| Spring Boot 4.x / JUnit 6 | 本文不涉及 | 注解包名与 BOM 有变化，不要直接照搬 |

---

**结论**：JUnit 5 的深度不在「记住多少个注解」，而在三件事——理解 `TestDescriptor` 树与扩展时点、理解 Spring `TestContext`/`ContextCache` 的共享语义、以及用真实运行结果而不是 `BUILD SUCCESS` 四个字来证明测试有效。本文所有 142 个用例都在 `java-demo-junit.git` 对应的工程里可复现。





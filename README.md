# java-demo-junit · Spring Boot 3.5 + JUnit 5 深度使用

> 一篇**有深度的技术博客**（1962 行 / 124 个代码块，含**第 17 节常用注解及参数速查表 8 大表**、第 18 节完整命令清单）+ 一个**零外部服务、可真实 `mvn test` 跑通**的 Spring Boot 示例工程。
> 本地 Windows 11（JDK 21.0.2 / Maven 3.6.3）实测 `Tests run: 142, Failures: 0, Errors: 0, Skipped: 1`，`BUILD SUCCESS`。

仓库地址：`https://pa.master336.cn:3080/share/java-demo-junit.git`

---

## 1. 这个仓库里有什么

| 内容 | 路径 |
| --- | --- |
| 深度技术博客（20 章 + 2 附录） | [`SpringBoot-JUnit5-深度使用技术博客.md`](./SpringBoot-JUnit5-深度使用技术博客.md) |
| 可运行示例工程（`mvn -B test` 一键跑通） | [`junit-demo/`](./junit-demo/) |
| 原始验证输出 | [`docs/verification/junit-build-final.txt`](./docs/verification/junit-build-final.txt) |
| 汇总与逐用例复核 | [`docs/verification/junit-test-summary.txt`](./docs/verification/junit-test-summary.txt) |

博客从 JUnit Platform 的 `TestDescriptor` 树与扩展时点讲起，覆盖生命周期、断言/假设、全部参数化数据源、动态测试、条件执行、扩展模型、并行与 Suite、Mockito、Spring TestContext / ContextCache、`@SpringBootTest` 全参数、10 余种测试切片、Bean 覆盖、事务与 Testcontainers，最后给出**逐参数核对过的注解速查表**和**逐条可复制的完整命令清单**。

## 2. 环境要求

| 项 | 实测值 |
| --- | --- |
| JDK | **21.0.2** |
| Maven | **3.6.3**（本机 `D:\Programs\apache-maven-3.6.3\bin\mvn.cmd`，本地仓库 `D:\maven\repo`） |
| Spring Boot | **3.5.16**（Spring Framework 6.2.19） |
| JUnit | Jupiter **5.12.2** / Platform **1.12.2** |
| Mockito | 5.17.0 |
| 数据库 | H2 2.3.232 内存库，**无需安装** |
| 网络 | 首次构建需访问 Maven Central（下载 data-jpa / hibernate / suite-engine 等） |

## 3. 快速开始

```bash
git clone https://pa.master336.cn:3080/share/java-demo-junit.git
cd java-demo-junit/junit-demo
mvn -B test 2>&1 | tee verify.log
echo "MVN_EXIT=${PIPESTATUS[0]}"
```

期望结尾：

```text
[WARNING] Tests run: 142, Failures: 0, Errors: 0, Skipped: 1
[INFO] BUILD SUCCESS
```

`Skipped: 1` 是 `LifecycleTest.intentionallyDisabled()` 故意演示 `@Disabled`。

**全部编译与运行命令**集中在博客**第 18 节「完整命令清单」**，与 `junit-demo/README.md` 一一对应。

## 4. 目录结构

```text
.
├── README.md
├── SpringBoot-JUnit5-深度使用技术博客.md   # 20 章，第 17 节速查表 / 第 18 节命令清单
├── docs/verification/
│   ├── junit-build-final.txt              # 全量 mvn -B test 原始输出
│   └── junit-test-summary.txt             # 汇总 + <testcase> 逐用例复核
├── junit-demo/
│   ├── pom.xml                            # spring-boot-starter-parent 3.5.16
│   ├── README.md                          # 工程说明、覆盖清单、已知简化
│   ├── src/main/java/com/example/junit/   # 13 个业务类（很小，只为被测试）
│   ├── src/main/resources/application.yml
│   ├── src/test/java/com/example/junit/
│   │   ├── jupiter/      9 个 Jupiter 测试类 + support/TraceExtension
│   │   ├── mockito/      MockitoShowcaseTest
│   │   ├── springboot/   10 个切片/集成测试类
│   │   └── suiteonly/    Suite 聚合演示
│   └── src/test/resources/
│       ├── junit-platform.properties      # 全局并行默认关闭（原因见 README）
│       ├── application-test.yml
│       ├── users.csv                       # @CsvFileSource
│       └── sql/users.sql                   # @Sql
├── .gitignore          # 排除 target/、*.class、*.jar、日志、IDE、本地密钥
└── .gitattributes      # 锁定 *.java / *.md / *.xml / *.sh / *.txt 跨平台 LF
```

## 5. 实测结论

| 检查 | 结果 |
| --- | --- |
| `mvn -B test` | `BUILD SUCCESS`，主代码 13 个源文件、测试代码 23 个源文件编译通过 |
| 汇总 | **142 tests / 0 failures / 0 errors / 1 skipped** |
| XML 逐用例复核 | `<testcase>=142, skipped=1, failures=0, errors=0`，与汇总一致 |
| 参数化 | 单个 `ParameterizedSourcesTest` 产生 **56 个用例**，覆盖 10 类数据源 |
| Spring 切片 | `@WebMvcTest` / `@DataJpaTest` / `@JdbcTest` / `@JsonTest` / `@RestClientTest` / `RANDOM_PORT` 全部真实加载上下文并通过 |
| 事务回滚 | `DataJpaSliceTest` 用 `@Order` 证明「上一个测试插入的数据在下一个测试不可见」 |
| javaagent 无关的字节码级验证 | 本工程不涉及 agent；改用 `@MockitoBean` + `MockMvc` 验证 Bean 替换与请求链路 |
| 版本事实 | 全部注解参数用 `javap` 对 5.12.2 / 6.2.19 的 class 文件核对 |

博客第 19 节记录了**构建过程中真实遇到并修复的 4 个问题**：`InvocationInterceptor` 签名、`MockitoSettings` 包路径、方法级扩展收不到 `BeforeAllCallback`、类级注解不能引用自身嵌套类。没有靠改断言回避任何一个。

## 6. 三个必须知道的注意点

1. **全局并行默认关闭**：`junit-platform.properties` 里 `parallel.enabled=false`。Spring TestContext 缓存并共享 `ApplicationContext`，全局并行会让 `@MockitoBean` / `@Sql` / `@DirtiesContext` 互相踩踏。博客第 9 章给出开启步骤与必须加的 `@ResourceLock`。
2. **`@Suite` 与 Surefire 会重复执行被选中的类**（本工程实测各跑两次），生产用 `@SelectPackages` + Surefire `<excludes>` 或独立模块规避。
3. **Surefire 3.5.4 对含 `@Nested` 的容器类，XML 头写 `tests="0"`**，但 `<testcase>` 齐全。判断真实执行数请数 `<testcase>`（博客 18.6 给出脚本）。

## 7. 约定

- 仓库**不含任何 API Key、服务器密码或连接脚本**；示例只做本机计算、H2 内存库与 Mock HTTP。
- `target/`、`*.class`、`*.jar`、`verify.log` 不入库；`.gitattributes` 保证源码在跨平台检出时保持 LF。
- 博客中标注「完整」的源码块与仓库文件逐字一致；Testcontainers 等**未在本工程运行**的示例已明确标注，不计入 142 个已验证用例。
- 工程是**教学实现**：业务代码刻意极小，重点是把测试 API 跑通，不示范领域建模或生产级数据迁移。

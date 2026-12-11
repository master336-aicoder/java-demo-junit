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

---

# 关于作者

> 源码猿（master336）—— 一个把「踩过的坑」写成「别人脚下的路」的技术作者。

## 一句话介绍

**源码猿（master336）**，现就职于**某公司**，担任**高级技术架构师 / 产品售前专家**（腾讯云开发者社区认证）。长期深耕 Java 后端与分布式架构，近年将主要精力投向 **AI Agent、大模型私有化部署与工程化落地**，坚持用「能跑通、可复现、讲原理」的标准写每一篇文章。

## 身份与平台

| 平台 | 主页 | 身份 / 荣誉 |
| --- | --- | --- |
| CSDN 博客 | [master336.blog.csdn.net](https://master336.blog.csdn.net) | 人工智能领域**新星创作者**，原力等级 **298**，累计获赞 **461** 次、评论 **86** 条 |
| 腾讯云开发者社区 | [cloud.tencent.com/developer/user/1558800](https://cloud.tencent.com/developer/user/1558800) | 认证作者 · 某公司｜高级技术架构师、产品售前专家 |

## 技术视野

作者的写作版图横跨「从底层到应用、从传统工程到 AI 原生」的完整链路：

- **后端与架构**：Java、Spring / SpringBoot / SpringCloud、微服务架构、Maven
- **数据与存储**：MySQL、Redis、PostgreSQL、Greenplum、GaussDB、ETL 与大数据处理
- **运维与基础设施**：Linux、Nginx、操作系统、网络协议（TCP/UDP、HTTP/HTTPS、OSI 七层模型）、RabbitMQ
- **前端与客户端**：JavaScript、CSS、Vue.js、HTML、Android、微信小程序
- **AI 与智能化**：机器学习、NLP、图像处理、数据分析、AIGC
- **AI 工程化（近期主线）**：AI Agent 架构与多智能体协同、Ollama / ComfyUI 私有大模型部署、MCP 协议、Skill 资产化、大模型评测与上下文召回

## 写作风格

不同于「Hello World 式」的速食教程，作者的文章有三个鲜明特点：

1. **讲透原理** —— 不满足于告诉你「怎么做」，更在意解释「为什么这么做」；
2. **给出可落地的工程** —— 完整目录结构、核心代码、硬件选型、避坑清单，拿来就能改；
3. **有数据、有出处** —— 明确区分哪些是实测、哪些是预测、哪些不可横向比较，拒绝拍脑袋结论。

近期在腾讯云开发者社区连续产出《用 CodeArts 把一个自托管云相册真正做完》《Ollama 私有大模型部署与生态配置完全指南》《从零构建 AI Agent：一份写给工程师的深度开发指南》《一次讲透 HTTP 与 HTTPS》等长文，几乎保持日更节奏。

## 联系方式

- CSDN：[https://master336.blog.csdn.net](https://master336.blog.csdn.net)
- 腾讯云开发者社区：[https://cloud.tencent.com/developer/user/1558800](https://cloud.tencent.com/developer/user/1558800)

---

## ☕ 支持作者

看到这里，说明你已经陪我读到了文章的最后。

如果这些文字曾经帮你**少踩一个坑、少熬一个夜、少走一次弯路**，那它就是有价值的。写作这件事，靠的不只是兴趣，还有一台够用的机器、几个付费的实验环境、以及愿意花在查证与实测上的时间。

**你的每一份支持，都会变成下一篇文章里的一个真实实验、一次更深入的拆解。**

> 不用有压力 —— 一杯咖啡的钱，就足够让我开心很久。
> 当然，一个点赞、一条评论、一次转发，同样是最好的鼓励。

### 打赏渠道

<div align="center">

| 微信支付 | 支付宝 |
| :---: | :---: |
| ![微信支付二维码](images/wx.png) | ![支付宝二维码](images/zfb.jpg) |
| *推荐使用微信支付* | *支持信用卡 / 花呗付款* |

</div>

### 不打烊的支持方式

如果不方便打赏，下面这些同样珍贵：

- 👍 **点赞** —— 让更多人看到这篇内容
- ⭐ **收藏** —— 下次要用时能第一时间找到
- 💬 **评论** —— 你的问题常常是下一篇选题的起点
- 🔗 **转发** —— 把有用的东西分享给需要的朋友

感谢每一位读到这里的人。我们下篇文章见。

---

*Made with ❤️ by 源码猿（master336）*

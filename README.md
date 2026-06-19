# Spring Bean Injector - IntelliJ IDEA Plugin

Right-click in a Java class → inject Spring Beans instantly. Supports Field Injection, Constructor Injection, smart scanning, @Qualifier auto-detection, categorized UI, i18n, and customizable settings.

[中文说明](#中文)

---

## Features

### Bean Scanning
- Spring stereotypes: `@Component`, `@Service`, `@Controller`, `@RestController`, `@Repository`, `@Configuration`
- `@Bean` methods (full `@Configuration` + lite mode on `@Component` classes)
- MyBatis `@Mapper` interfaces
- Custom annotation registration via `SpringBeanScanner.registerCustomAnnotation()`

### Injection Methods
| Method | Description |
|--------|-------------|
| Field Injection (`@Autowired`) | `@Autowired private Xxx xxx;` |
| Field Injection (`@Resource`) | `@Resource private Xxx xxx;` (auto-detects javax vs jakarta) |
| Constructor Injection (Lombok) | `@RequiredArgsConstructor` + `private final` fields |
| Constructor Injection (generate) | Explicit constructor generation; auto-merges into existing constructors |

### @Qualifier Support
- Auto-detected when multiple beans share the same injection type
- `@Qualifier` placed on constructor parameters (not fields) for explicit constructor injection
- `@Resource(name="xxx")` used instead of `@Qualifier` for `@Resource` injection

### Interface-aware Injection
If a bean class implements exactly one non-JDK interface, injection uses the interface type.  
`UserServiceImpl implements UserService` → injects `UserService`

### Smart Naming
- I-prefix stripping: `IUserService` → `userService`
- JavaBeans `Introspector.decapitalize()`: `URLHandler` → `URLHandler`, `MyBatisConfig` → `myBatisConfig`
- Custom `@Service("myName")` / `@Bean("myName")` names take priority
- Duplicate prevention: existing fields are skipped; naming conflicts append numeric suffixes

### Categorized Collapsible List
Controller / Service / Repository / Mapper / Third-party Bean / Configuration / Component — with expand/collapse groups, real-time search, and right-aligned fully-qualified class names.

### Settings (Tools → Spring Bean Injector)
- Language: English / Chinese (technical terms always unlocalized)
- Bean Type Filter: enable/disable categories in search results
- Injection Method Filter: show/hide injection options in the popup menu

---

## Quick Start

1. Right-click in a Java class or press **Alt+A**
2. Select injection type from the popup
3. Search and select target bean(s) — multi-select supported
4. Annotations, imports, and fields are generated automatically

---

## Examples

### Field Injection
```java
// Before
public class OrderService {
}

// After (Field Injection — @Autowired)
@Autowired
private UserService userService;

// After (Field Injection — @Resource)
@Resource
private UserService userService;
```

### Constructor Injection (Lombok)
```java
// After
@RequiredArgsConstructor
public class OrderService {
    private final UserService userService;
}
```

### Constructor Injection (generate)
```java
// After
public class OrderService {
    private final UserService userService;

    public OrderService(UserService userService) {
        this.userService = userService;
    }
}
```

### @Qualifier Scenario
```java
// Two UserService implementations exist → @Qualifier auto-generated
@Autowired
@Qualifier("userServiceImpl")
private UserService userServiceImpl;
```

---

## Project Structure

```
com.xiaolin.beanInjector/
├── actions/              # Action entry point
│   └── SpringBeanInjectAction.java
├── injector/             # Injection generators
│   ├── FieldInjector.java
│   └── ConstructorInjector.java
├── model/                # Data model
│   └── BeanInfo.java
├── service/              # Bean scanning service
│   └── SpringBeanScanner.java
├── ui/                   # Dialog & UI
│   └── BeanSelectionDialog.java
├── util/                 # Utilities
│   ├── BeanNameGenerator.java
│   └── PsiUtil.java
├── i18n/                 # Internationalization
│   └── I18n.java
└── settings/             # Settings UI & state
    ├── PluginSettings.java
    └── PluginSettingsConfigurable.java
```

---

## Build

### Prerequisites
- IntelliJ IDEA 2022.3+
- JDK 17+
- Gradle 8.6+

### Build Plugin
```bash
./gradlew buildPlugin
```

Output: `build/distributions/Spring-bean-injector-1.0.0.zip`

### Run Tests
```bash
./gradlew test
```

### Run in Sandbox IDE
```bash
./gradlew runIde
```

---

## Requirements
- Spring Boot / Spring Framework project
- Lombok (optional — only required for Lombok-style constructor injection)

---

## License

MIT License

## Author

**xiaolin**  
Email: 2023571659@qq.com  
GitHub: [https://github.com/xiaolinnnnnnn](https://github.com/xiaolinnnnnnn)

---

## <a id="中文"></a>中文说明

Spring Bean 注入器 — IntelliJ IDEA 插件。右键 → 快速注入 Spring Bean。

### 功能
- **Bean 扫描**：`@Component`, `@Service`, `@Controller`, `@RestController`, `@Repository`, `@Configuration`, `@Bean` 方法, MyBatis `@Mapper`, 自定义注解
- **字段注入**：`@Autowired` / `@Resource`（自动识别 javax/jakarta）
- **构造器注入**：Lombok `@RequiredArgsConstructor` / 显式构造函数（自动合并已有构造器）
- **@Qualifier**：同一注入类型多实现时自动添加，显式构造器模式下仅在参数上
- **接口感知注入**：实现类仅有一个业务接口时以接口类型注入
- **智能命名**：I 前缀剥离、标准 JavaBeans 命名、@Bean 自定义名
- **分类折叠列表**：Controller / Service / Repository / Mapper / 第三方Bean / Configuration / Component
- **设置页面**：Tools → Spring Bean Injector，语言切换、类型过滤、方式过滤
- **国际化**：中英文界面，专有名词不翻译

### 使用
1. 右键 Java 类 或 按 **Alt+A**
2. 选择注入方式
3. 搜索并选择目标 Bean（可多选）
4. 注解、导入和字段自动生成

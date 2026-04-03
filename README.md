# Spring Boot Bean Injector - IntelliJ IDEA 插件

一个用于在 Spring Boot 项目中快速自动注入 Bean 的 IntelliJ IDEA 插件。

## 🎯 功能特性

### 1. 字段注入（Field Injection）
- 使用 `@Autowired` 注解进行字段注入
- 自动生成 private 字段
- 自动导入必要的类

### 2. 构造函数注入（Constructor Injection）
- 使用 Lombok 的 `@RequiredArgsConstructor` 注解
- 生成 `private final` 字段
- 符合最佳实践的依赖注入方式

### 3. 智能 Bean 扫描
- 自动扫描主启动类所在包及其子包
- 识别所有 Spring 组件：
  - `@Component`
  - `@Service`
  - `@Repository`
  - `@Controller`
  - `@RestController`

### 4. 搜索功能
- 实时搜索过滤 Bean 列表
- 支持按类名和包名搜索
- 双击即可快速注入

### 5. 防重复注入
- 自动检测已存在的字段
- 避免重复注入同一个 Bean

## 📦 项目结构

```
com.xiaolin.beanInjector/
├── action/                        # Action 类（用户交互入口）
│   ├── BeanInjectActionGroup.kt   # 主菜单项
│   ├── FieldInjectionAction.kt    # 字段注入 Action
│   └── ConstructorInjectionAction.kt  # 构造函数注入 Action
├── service/                       # 服务层（业务逻辑）
│   ├── BeanScannerService.kt      # Bean 扫描服务
│   └── BeanInjectorService.kt     # Bean 注入服务
├── ui/                            # UI 层
│   └── BeanSelectionDialog.kt     # Bean 选择对话框
├── model/                         # 数据模型
│   └── BeanInfo.kt                # Bean 信息模型
└── util/                          # 工具类
    └── SpringUtil.kt              # Spring 相关工具
```

## 🚀 使用方法

### 步骤 1：右键菜单
在任意 Java 类文件中右键点击，选择 **"Injecting a bean in Spring Boot"**

### 步骤 2：选择注入方式
- **Field Injection** - 字段注入（使用 @Autowired）
- **Constructor injection** - 构造函数注入（使用 @RequiredArgsConstructor）

### 步骤 3：选择 Bean
在弹出的对话框中：
1. 使用搜索框快速查找需要的 Bean
2. 点击选中或双击目标 Bean

### 步骤 4：完成注入
插件会自动：
- 添加必要的注解
- 生成字段声明
- 导入所需的类
- 格式化代码

## 💡 示例

### 字段注入示例

**注入前：**
```java
@Service
public class OrderService {
    
}
```

**点击 Field Injection 选择 UserService 后：**
```java
@Service
public class OrderService {
    
    @Autowired
    private UserService userService;
}
```

### 构造函数注入示例

**注入前：**
```java
@Service
public class OrderService {
    
}
```

**点击 Constructor injection 选择 UserService 后：**
```java
@Service
@RequiredArgsConstructor
public class OrderService {
    
    private final UserService userService;
}
```

## ⚙️ 技术架构

### 核心模块说明

#### 1. action 包 - 用户交互层
- `BeanInjectActionGroup`: 主菜单项，负责显示和启用控制
- `FieldInjectionAction`: 字段注入动作实现
- `ConstructorInjectionAction`: 构造函数注入动作实现

#### 2. service 包 - 业务逻辑层
- `BeanScannerService`: 负责扫描项目中的 Spring Bean
  - 使用 PSI API 分析项目结构
  - 查找带有 Spring 注解的类
  - 支持包路径过滤
- `BeanInjectorService`: 负责执行代码注入
  - 使用 WriteCommandAction 安全修改代码
  - 自动处理导入语句
  - 防重复注入检查

#### 3. ui 包 - 用户界面层
- `BeanSelectionDialog`: 自定义对话框
  - 集成搜索功能
  - 实时过滤列表
  - 自定义单元格渲染器

#### 4. model 包 - 数据模型
- `BeanInfo`: Bean 信息数据载体
  - 完全限定名
  - 简单名称
  - PSI 类对象引用

#### 5. util 包 - 工具类
- `SpringUtil`: Spring 项目工具类
  - 项目类型检测
  - PSI 类查找

## 🔧 开发指南

### 扩展新的注入方式

1. 在 `BeanSelectionDialog.InjectionType` 枚举中添加新类型
2. 在 `BeanInjectorService` 中添加对应的注入方法
3. 创建新的 Action 类或在现有 Action 中处理新类型

### 自定义 Bean 扫描规则

修改 `BeanScannerService.scanBeans()` 方法中的注解列表：

```kotlin
val springAnnotations = listOf(
    "org.springframework.stereotype.Component",
    "org.springframework.stereotype.Service",
    // 添加自定义注解
    "com.example.CustomAnnotation"
)
```

## 📝 注意事项

1. **Lombok 依赖**: 使用构造函数注入需要项目包含 Lombok 依赖
2. **Spring Boot 项目**: 插件仅在 Spring Boot 项目中可用
3. **包结构**: 确保主启动类带有 `@SpringBootApplication` 注解

## 🛠️ 构建和运行

### 前提条件
- IntelliJ IDEA 2024.1+
- JDK 17+
- Gradle 8.6+

### 构建命令
```bash
./gradlew buildPlugin
```

### 运行调试
```bash
./gradlew runIde
```

### 打包发布
```bash
./gradlew buildPlugin
```

构建产物位于：`build/distributions/`

## 📄 许可证

MIT License

## 👥 作者

xiaolin  
Email: 2023571659@qq.com  
GitHub: https://github.com/shuaitongfan-dotcom

# Spring Boot Bean Injector - IDEA 插件

这是一个用于在 Spring Boot 项目中快速自动注入 Bean 的 IDEA 插件。

## 功能特性

### 1. 字段注入（Field Injection）
- 使用 `@Autowired` 注解进行字段注入
- 自动生成 private 字段
- 自动导入相关类

### 2. 构造函数注入（Constructor Injection）
- 使用 Lombok 的 `@RequiredArgsConstructor` 注解
- 生成 `private final` 字段
- 符合依赖注入最佳实践

### 3. 智能 Bean 扫描
- 自动扫描项目中的所有 Spring Bean
- 支持以下注解：
  - `@Component`
  - `@Controller`
  - `@Service`
  - `@Repository`
  - `@RestController`
  - `@Configuration`
- 排除当前类，避免重复注入

### 4. 搜索功能
- 弹出式搜索框，方便快速查找 Bean
- 显示 Bean 的类名和包名
- 按类名排序，便于浏览

## 使用方法

1. **打开任意 Java 类文件**
2. **右键点击编辑区**
3. **选择 "Injecting a bean in Spring Boot"**
4. **选择注入方式：**
   - `Field Injection` - 字段注入
   - `Constructor injection` - 构造函数注入
5. **在搜索框中选择要注入的 Bean**
6. **完成注入**

## 示例

### 字段注入示例

注入前：
```java
@Service
public class UserService {
    // 空类
}
```

注入 UserRepository 后：
```java
@Service
public class UserService {
    
    @Autowired
    private UserRepository userRepository;
}
```

### 构造函数注入示例

注入前：
```java
@Service
public class UserService {
    // 空类
}
```

注入 UserRepository 后：
```java
@Service
@RequiredArgsConstructor
public class UserService {
    
    private final UserRepository userRepository;
}
```

## 技术实现

### 项目结构
```
src/main/kotlin/com/xiaolin/testdemo/action/
├── BeanInjectAction.java              # 主菜单动作
├── FieldInjectAction.java             # 字段注入动作
├── ConstructorInjectAction.java       # 构造函数注入动作
├── BaseInjectAction.java              # 工具类（核心逻辑）
├── FieldInjectionExecutor.java        # 字段注入执行器
├── ConstructorInjectionExecutor.java  # 构造函数注入执行器
└── InjectionType.java                 # 注入类型枚举
```

### 核心技术
- **PSI API**: IntelliJ 的代码分析 API，用于读取和修改 Java 代码
- **AnnotatedElementsSearch**: 高效搜索带有特定注解的类
- **JBPopupFactory**: 创建搜索弹窗
- **WriteCommandAction**: 安全地修改代码
- **JavaCodeStyleManager**: 自动管理代码风格和导入

### 注意事项

1. **Lombok 依赖**: 构造函数注入需要项目包含 Lombok 依赖
2. **Bean 识别**: 插件会扫描主启动类所在包及其子包的所有 Bean
3. **重复检测**: 插件会自动检测是否已存在同名字段，避免重复注入
4. **性能优化**: 使用并行搜索和缓存机制提高扫描速度

## 开发说明

### 构建要求
- JDK 17
- IntelliJ IDEA 2024.1+
- Gradle 8.6+

### 构建命令
```bash
./gradlew buildPlugin
```

### 运行调试
```bash
./gradlew runIde
```

## 版本历史

### 1.0.0
- 初始版本
- 支持字段注入和构造函数注入
- 智能 Bean 扫描和搜索功能

## 开发者
xiaolin (林)

## 许可证
MIT License

# Spring Boot Bean Injector 插件使用说明

## 插件功能
这是一个 IntelliJ IDEA 插件，用于在 Spring Boot 项目中快速自动注入 Bean。支持两种注入方式：
1. **Field Injection（字段注入）** - 使用 `@Autowired` 注解进行字段注入
2. **Constructor Injection（构造器注入）** - 使用 Lombok 的 `@RequiredArgsConstructor` 注解进行构造器注入，字段为 `private final` 修饰

## 安装步骤

### 方法 1：直接安装已编译的插件包
1. 找到编译生成的插件包：`D:\idea projects\test-demo\build\distributions\test-demo-1.0-SNAPSHOT.zip`
2. 打开 IDEA，进入 `File -> Settings -> Plugins`
3. 点击齿轮图标 ⚙️，选择 `Install Plugin from Disk...`
4. 选择 `test-demo-1.0-SNAPSHOT.zip` 文件
5. 重启 IDEA

### 方法 2：通过 Gradle 任务安装到开发环境
插件已经自动安装到 IDEA 沙箱环境，位置在：
```
D:\idea projects\test-demo\build\idea-sandbox
```

如果要安装到您的主 IDEA：
1. 按照方法 1 安装 zip 包

## 使用方法

1. **打开一个 Spring Boot 项目**
   - 确保项目中有 Spring Bean（使用 `@Component`, `@Service`, `@Controller`, `@RestController` 等注解的类）

2. **在需要注入 Bean 的类中**
   - 将光标放在类中的任意位置（不能在方法内部）
   - 右键点击，选择 `Injecting a bean in Spring Boot`
   
3. **选择注入方式**
   - 会弹出一个二级菜单，包含两个选项：
     - `Field Injection` - 字段注入
     - `Constructor Injection` - 构造器注入

4. **搜索并选择要注入的 Bean**
   - 点击任一注入方式后，会弹出一个搜索对话框
   - 在搜索框中输入 Bean 名称的关键字
   - 列表会显示项目中所有的 Spring Bean，包括：
     - Component
     - Service
     - Controller
     - RestController
     - Repository
     - Configuration

5. **确认注入**
   - 选择要注入的 Bean，点击 OK
   - 插件会自动：
     - 添加字段声明
     - 添加相应的注解（`@Autowired` 或 `@RequiredArgsConstructor`）
     - 添加必要的 import 语句
     - 格式化代码

## 示例

### Field Injection 示例

**注入前：**
```java
package com.example.demo.service;

import org.springframework.stereotype.Service;

@Service
public class UserService {
    // 需要注入 UserService
}
```

**注入后（选择 UserController 进行注入）：**
```java
package com.example.demo.service;

import com.example.demo.controller.UserController;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

@Service
public class UserService {
    
    @Autowired
    private UserController userController;
    
    // 需要注入 UserService
}
```

### Constructor Injection 示例

**注入前：**
```java
package com.example.demo.service;

import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

@Service
public class UserService {
    // 需要注入 UserRepository
}
```

**注入后（选择 UserRepository 进行注入）：**
```java
package com.example.demo.service;

import com.example.demo.repository.UserRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

@Service
@RequiredArgsConstructor
public class UserService {
    
    private final UserRepository userRepository;
    
    // 需要注入 UserService
}
```

## 注意事项

1. **必须在 Java 文件中才能看到菜单项**
   - 右键菜单只在 Java 源文件中显示

2. **需要在 Spring Boot 项目中**
   - 插件会扫描项目中的所有 Spring Bean
   - 如果项目不是 Spring Boot 项目，可能找不到任何 Bean

3. **Lombok 依赖**
   - 使用 Constructor Injection 需要项目中有 Lombok 依赖
   - 如果没有 Lombok，`@RequiredArgsConstructor` 注解不会生效

4. **防止重复注入**
   - 插件会检查是否已存在同名字段，避免重复注入

5. **性能优化**
   - 插件使用了缓存机制，第一次扫描 Bean 后会将结果缓存
   - 如果项目结构发生变化（新增/删除 Bean），缓存会自动刷新

## 技术实现

- **开发语言**: Java 17
- **IDEA 版本**: 2024.1.7 (IC)
- **Gradle 版本**: 8.6
- **IntelliJ Platform**: 2024.3.1.1

### 项目结构
```
src/main/java/com/xiaolin/testdemo/
├── actions/
│   └── SpringBeanInjectAction.java      # 主 Action，处理右键菜单
├── injector/
│   ├── FieldInjector.java               # 字段注入实现
│   └── ConstructorInjector.java         # 构造器注入实现
├── model/
│   └── BeanInfo.java                    # Bean 信息模型
├── service/
│   └── SpringBeanScanner.java           # Spring Bean 扫描服务
└── ui/
    └── BeanSelectionDialog.java         # Bean 选择对话框 UI
```

## 故障排除

### 问题 1：右键菜单中没有看到插件选项
**解决方案：**
1. 确保在 Java 文件中（.java 文件）
2. 确保不是在注释或字符串中
3. 重启 IDEA
4. 检查插件是否已启用：`File -> Settings -> Plugins -> Installed`

### 问题 2：点击菜单后没有反应
**解决方案：**
1. 确保当前文件是一个有效的 Java 类
2. 确保光标在类定义中，而不是在方法内部
3. 查看 IDEA 日志：`Help -> Show Log in Explorer`

### 问题 3：找不到 Bean
**解决方案：**
1. 确保项目是 Spring Boot 项目
2. 确保 Bean 类上有正确的 Spring 注解
3. 重新构建项目：`Build -> Rebuild Project`
4. 清除缓存：`File -> Invalidate Caches / Restart`

## 开发者信息

- **作者**: xiaolin
- **邮箱**: 2023571659@qq.com
- **GitHub**: https://github.com/shuaitongfan-dotcom

## 更新日志

### v1.0-SNAPSHOT
- 初始版本发布
- 支持 Field Injection
- 支持 Constructor Injection
- 支持 Bean 搜索功能
- 防止重复注入
- 自动添加 import 语句

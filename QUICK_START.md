# Spring Boot Bean Injector - 快速开始指南

## ✅ 问题已修复

### 修复内容
1. **菜单项灰色问题** ✓ - 现在在 Java 文件中可以点击
2. **无法识别类的问题** ✓ - 改进了类的查找逻辑，使用 PSI API 正确识别

### 新增功能
- 智能类查找：使用 `PsiTreeUtil.getParentOfType()` 准确定位光标所在的类
- 容错处理：如果光标位置没有元素，自动查找文件中的第一个类
- 支持多种位置：无论在类的哪个位置（字段、方法、注解等）都能正确识别

## 📦 重新安装插件

### 步骤 1：关闭 IDEA
确保 IntelliJ IDEA 完全退出

### 步骤 2：删除旧版本（可选）
如果之前安装过，建议先卸载旧版本：
- `File -> Settings -> Plugins -> Installed`
- 找到 "Spring Boot Bean Injector"
- 点击卸载

### 步骤 3：安装新版本
1. 打开 IntelliJ IDEA
2. `File -> Settings -> Plugins`
3. 点击齿轮图标 ⚙️
4. 选择 `Install Plugin from Disk...`
5. 选择文件：`D:\idea projects\test-demo\build\distributions\test-demo-1.0-SNAPSHOT.zip`
6. 点击 OK 并重启 IDEA

## 🎯 使用方法

### 方法 1：右键菜单
1. **打开任意 Java 类文件**（Service、Controller、Component 等）
2. **将光标放在类中任意位置**：
   ```java
   package com.example.demo.service;
   
   @Service
   public class UserService {  // <-- 或者放在这里
       
       // 或者放在这些空白区域 ✓
       
       public void doSomething() {
           // 甚至可以放在方法内部 ✓
       }
   }
   ```
3. **右键点击**编辑区
4. **选择** "Injecting a bean in Spring Boot"
5. **选择注入方式**：
   - Field Injection（字段注入）
   - Constructor Injection（构造器注入）
6. **搜索并选择要注入的 Bean**
7. **点击 OK**，完成注入

### 方法 2：主菜单
1. 打开 Java 类文件
2. 点击顶部菜单 `Code`
3. 选择 "Injecting a bean in Spring Boot"
4. 后续步骤同上

### 方法 3：快捷键（推荐）
1. 按两次 `Shift` 键
2. 输入 "Injecting a bean"
3. 选择对应的选项
4. 后续步骤同上

## ✨ 功能演示

### Field Injection 示例

**注入前：**
```java
package com.example.demo.controller;

import org.springframework.web.bind.annotation.RestController;

@RestController
public class UserController {
    // 想注入 UserService
}
```

**操作步骤：**
1. 右键 -> Injecting a bean in Spring Boot
2. 选择 Field Injection
3. 搜索 "UserService"
4. 点击 OK

**注入后：**
```java
package com.example.demo.controller;

import com.example.demo.service.UserService;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.web.bind.annotation.RestController;

@RestController
public class UserController {
    
    @Autowired
    private UserService userService;
    
    // 想注入 UserService
}
```

### Constructor Injection 示例

**注入前：**
```java
package com.example.demo.service;

import org.springframework.stereotype.Service;

@Service
public class OrderService {
    // 想注入 UserRepository
}
```

**操作步骤：**
1. 右键 -> Injecting a bean in Spring Boot
2. 选择 Constructor Injection
3. 搜索 "UserRepository"
4. 点击 OK

**注入后：**
```java
package com.example.demo.service;

import com.example.demo.repository.UserRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

@Service
@RequiredArgsConstructor
public class OrderService {
    
    private final UserRepository userRepository;
    
    // 想注入 UserRepository
}
```

## 🔍 Bean 扫描范围

插件会自动扫描项目中所有带有以下注解的类：

- ✅ `@Component` - 通用组件
- ✅ `@Service` - 服务层
- ✅ `@Controller` - 控制器层
- ✅ `@RestController` - RESTful 控制器
- ✅ `@Repository` - 数据访问层
- ✅ `@Configuration` - 配置类

## ⚠️ 注意事项

### 1. 确保项目是 Spring Boot 项目
插件依赖 Spring Framework，如果不是 Spring Boot 项目，可能找不到任何 Bean。

### 2. 确保 Bean 有正确的注解
普通的 Java 类不会被扫描到，必须添加 Spring 注解。

### 3. Lombok 依赖（构造器注入）
使用 Constructor Injection 需要项目中有 Lombok 依赖：

**Maven:**
```xml
<dependency>
    <groupId>org.projectlombok</groupId>
    <artifactId>lombok</artifactId>
    <optional>true</optional>
</dependency>
```

**Gradle:**
```groovy
compileOnly 'org.projectlombok:lombok'
annotationProcessor 'org.projectlombok:lombok'
```

### 4. 防止重复注入
插件会检查是否已存在同名字段，避免重复注入。

### 5. 自动格式化代码
注入完成后，插件会自动调用 IDEA 的代码格式化功能。

## 🐛 故障排除

### 问题 1：点击后显示 "Invalid Location"
**原因**：当前文件不是有效的 Java 类文件

**解决方案**：
- 确保打开的是 `.java` 源文件，而不是反编译的 `.class` 文件
- 确保文件是一个完整的 Java 类，而不是接口或枚举

### 问题 2：找不到想要的 Bean
**原因**：Bean 没有被扫描到

**解决方案**：
1. 检查 Bean 类是否有 Spring 注解
2. 等待 IDEA 完成索引（右下角进度条完成）
3. 重新构建项目：`Build -> Rebuild Project`

### 问题 3：注入后代码报错
**原因**：缺少必要的依赖或导入

**解决方案**：
- 检查是否有 Spring 依赖
- 检查是否配置了 Lombok（如果使用构造器注入）
- 手动添加缺失的 import 语句

### 问题 4：对话框中没有显示任何 Bean
**原因**：项目索引未完成或不是 Spring Boot 项目

**解决方案**：
1. 等待 IDEA 完成索引
2. 确认项目是 Spring Boot 项目
3. 检查 pom.xml 或 build.gradle 是否有 Spring 依赖

## 📝 技术细节

### 核心改进

#### 1. 智能类查找算法
```java
// 使用 PSI API 正确查找包含的类
PsiClass containingClass = PsiTreeUtil.getParentOfType(elementAtCaret, PsiClass.class);

// 如果找不到，使用文件中的第一个类
if (containingClass == null) {
    return findFirstClass(psiFile);
}
```

#### 2. 容错处理
```java
// 即使光标位置没有元素，也能找到类
if (elementAtCaret == null) {
    return findFirstClass(psiFile);
}
```

#### 3. 支持多种位置
无论光标在：
- 类声明行
- 字段区域
- 方法内部
- 注解附近
- 空白区域

都能正确识别！

## 📞 技术支持

如果遇到问题，请提供以下信息：

1. **IDEA 版本**：例如 2024.3.1.1
2. **插件版本**：test-demo-1.0-SNAPSHOT
3. **项目类型**：Maven 或 Gradle
4. **错误信息**：完整的错误堆栈
5. **复现步骤**：如何操作会出现问题

## 📄 更新日志

### v1.0-SNAPSHOT (最新)
- ✅ 修复菜单项灰色问题
- ✅ 修复类识别问题
- ✅ 改进 PSI API 调用
- ✅ 增加容错处理
- ✅ 优化用户体验

---

**作者**: xiaolin  
**邮箱**: 2023571659@qq.com  
**GitHub**: https://github.com/shuaitongfan-dotcom

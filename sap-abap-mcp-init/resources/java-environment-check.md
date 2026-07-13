# Java 环境检查

用于 `sap-abap-mcp` 初始化前的本机环境确认。

## 建议检查项

- `java -version` 是否可用
- `javac -version` 是否可用
- `JAVA_HOME` 是否指向 JDK 17
- Java 运行时版本是否为 17.x
- RFC 模式下 `sapjco3.jar` 和本机动态库目录是否可用

## 推荐命令

```bash
java -version
javac -version
echo "$JAVA_HOME"
```

## 通过标准

- `java` 和 `javac` 都能正常执行
- 版本为 Java 17
- 如果选择 RFC 模式，JCo 目录存在且包含对应平台的本机库

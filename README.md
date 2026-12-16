# Nettyx

<p align="center">
  <img src="https://img.shields.io/maven-central/v/io.github.fbbzl/nettyx?style=flat-square&label=Maven%20Central" alt="Maven Central">
  <img src="https://img.shields.io/github/license/fbbzl/nettyx?style=flat-square" alt="License">
  <img src="https://img.shields.io/badge/JDK-21+-orange?style=flat-square" alt="JDK">
  <img src="https://img.shields.io/badge/Netty-4.2.x-009688?style=flat-square" alt="Netty">
</p>

<p align="center">
  <b>🚀 Ultra-lightweight Netty framework</b><br>
  <sub>Lightweight, fast, and ready for production — for TCP and Serial</sub>
</p>

---

## 🌟 Highlights

| | Feature | Description |
|---|---------|-------------|
| ⚡ | **Lightweight** | Ultra-thin wrapper over Netty 4.2.x, zero extra overhead |
| 🔌 | **Multi-Protocol** | TCP · Serial (Rxtx/Jsc) — unified template API |
| 🧩 | **Struct Serializer** | Declarative binary protocol — annotate your POJO, done |
| 🔧 | **Function-first** | Functional handlers, interceptors, heartbeats — less boilerplate |

---

## 📦 Install

```xml
<dependency>
    <groupId>io.github.fbbzl</groupId>
    <artifactId>nettyx</artifactId>
    <version>2.6.40</version>
</dependency>
```

```groovy
implementation 'io.github.fbbzl:nettyx:2.6.40'
```

---

## 🧭 Quick Start

### TCP Server

This example uses the generic server template from the current source tree.

```java
ServerTemplate<NioSocketChannel> server = new ServerTemplate<>(8080) {
    @Override
    protected ChannelInitializer<NioSocketChannel> childChannelInitializer() {
        return new ChannelInitializer<>() {
            @Override
            protected void initChannel(NioSocketChannel ch) {
                ch.pipeline().addLast(new SimpleChannelInboundHandler<ByteBuf>() {
                    @Override
                    protected void channelRead0(ChannelHandlerContext ctx, ByteBuf msg) {
                        ctx.writeAndFlush(Unpooled.copiedBuffer("Hello\n", StandardCharsets.UTF_8));
                    }
                });
            }
        };
    }
};
server.bind();
```

### Struct Serializer — Declare your protocol

```java
@Struct
public class Login {
    @ToCharSequence(bufferLength = 32) String  username;
    @ToArray(10)                       byte[]  password;
    @Chunk(length = 8)                 byte[]  reserved;
}
```

```java
Login login = StructSerializer.toStruct(buf, Login.class);
byte[] bytes = StructSerializer.toBytes(login);
```

### XML schema

Define custom integers in a separate `types.xml` document. `length` is a byte width from 1 to 8,
and `signed` must be `true` or `false`.

```xml
<types>
    <uint24_t type="integer" length="3" signed="false"/>
</types>
```

Structure names come from their XML tags. This `device.xml` document defines `device.packet`.

```xml
<structs namespace="device">
    <packet endian="LE">
        <uint24_t name="id"/>
        <array name="values" array-length="3"><uint24_t/></array>
    </packet>
</structs>
```

```java
SchemaContext context = SchemaContext.load("device.xml", "types.xml");
SchemaSerializer serializer = context.serializer("device.packet");
Map<String, Object> values = serializer.doDeserialize(buffer);
```

Loading collects all type definitions before resolving structure fields, regardless of file order.
Each load uses its own read-only type table and retains all built-in types. Duplicate names and
invalid definitions fail initialization. Custom XML definitions currently support `integer`.

| Byte width | Signed Java value | Unsigned Java value |
|---|---|---|
| 1 | `Byte` | `Short` |
| 2 | `Short` | `Integer` |
| 3 | `Integer` | `Integer` |
| 4 | `Integer` | `Long` |
| 5–7 | `Long` | `Long` |
| 8 | `Long` | `BigInteger` |

Writers accept the Java type returned by readers and validate the integer range. Names preserve case.
Nested structures use `<ref name="point" struct="geo.Point"/>`, with the referenced XML included in
the same load. The following XML and type-registration changes were introduced in version 2.6.39.
Migrate `<struct name="packet">` to `<packet>` and its matching closing tag.
Custom type definitions belong under a `<types>` root. The public `SchemaTypeRegister.register`
methods have been removed. `SchemaTypeRegister.resolve` resolves built-in names.

### Serial Port — RXTX

```java
SingleRxtxChannelTemplate serial = new SingleRxtxChannelTemplate("COM1") {
    @Override
    protected ChannelInitializer<RxtxChannel> channelInitializer() {
        return ch -> ch.pipeline().addLast(new StringCodec());
    }
};
serial.connect(true);
serial.writeAndFlush("Hello");
```

---

## 📚 Modules

```
action                               Functional interfaces & utilities
channel                              Channel extensions
  ├── enhanced                       Optimized OIO byte stream
  └── serial                         Rxtx / Jsc serial channels
codec                                Codecs
  ├── ByteArrayCodec                 Byte array ↔ ByteBuf
  ├── DelimiterBasedFrameCodec       Delimiter-based framing
  ├── EscapeCodec                    Escape / sensitive-word replacement
  ├── StartEndFlagFrameCodec         Start/end flag delimiter
  ├── StringMessageCodec             String codec
  └── StructCodec                    Struct serializer codec
event                                Netty event utilities
exception                            Custom runtime exceptions
handler                              Pipeline handlers
  ├── ChannelInterceptor             Pre-read/write interception
  ├── ActionIdleStateHandler         Parameterized idle-state handler
  ├── ActionReadTimeoutHandler       Parameterized read timeout
  ├── ActionWriteTimeoutHandler      Parameterized write timeout
  ├── ChannelAdvice                  Inbound / outbound advice
  ├── IdledHeartBeater               Auto heartbeat on idle
  └── MessageFilter                  Message content filter
serializer                           Serialization
  └── struct                         Binary struct serializer (annotation-driven)
template                             Application templates
  ├── serial/jsc                     Multi/single Jsc channel client
  ├── serial/rxtx                    Multi/single Rxtx channel client
  ├── tcp/client                     Multi/single TCP client + server detector
  ├── tcp/server                     TCP server
util                                 Utilities
  ├── Bins                           Binary bit/array tools
  ├── CommPorts                      Serial port utility
  ├── EndianKit                      Endian conversion
  ├── HexKit                         Hex encode/decode
  └── ...
```

---

## 🧪 Build

```bash
mvn clean install -DskipTests
```

> ℹ️ Tests require hardware (serial ports). Run with caution.

---

## 🔗 Links

| | |
|---|------|
| 🌐 | [GitHub](https://github.com/fbbzl/nettyx) |
| 🇨🇳 | [Gitee](https://gitee.com/fbbzl/nettyx) |
| 📖 | [Blog / Examples](https://blog.csdn.net/fbbwht) |
| 🛠️ | [JetBrains IDEA](https://www.jetbrains.com) — Ultimate license sponsored |

---

## 🙏 Gratitude

> First of all, I would like to thank my family for giving me enough time to focus on this project, then I would like to thank JetBrains for giving me the Ultimate Edition of the IDEA, and finally I would like to thank myself.
>
> Hopefully, this framework will save you even a minute of development time.

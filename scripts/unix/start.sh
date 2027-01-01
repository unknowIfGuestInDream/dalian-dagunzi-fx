#!/usr/bin/env bash
#
# 大连打滚子（Linux / macOS 便携版）启动脚本。
#
# 优先使用随包内置的精简 JRE（与脚本同目录下的 jre/），缺失时回退到系统已安装的 java。
# 这样 Package 工作流产出的 macOS / Ubuntu 压缩包即可「开箱即用」，无需用户自行安装 Java。
#
# 运行期参数 --enable-native-access=ALL-UNNAMED 与应用内 applicationDefaultJvmArgs、jpackage
# 的 --java-options 保持一致：libgdx/LWJGL 通过 System.load 加载本地库，JDK 24+ 默认会对未授权的
# 本地访问打印告警，显式授权后消除告警。

set -euo pipefail

# 切换到脚本所在目录，保证相对路径（jre/、dalian-dagunzi.jar、lib/）解析正确。
DIR="$(cd "$(dirname "$0")" && pwd)"
cd "$DIR"

JAVA_BIN="./jre/bin/java"
if [ ! -x "$JAVA_BIN" ]; then
  if command -v java >/dev/null 2>&1; then
    JAVA_BIN="java"
  else
    echo "未找到可用的 Java 运行时：既无内置 jre/ 也无系统 java，请安装 Java 25 或使用内置 JRE 的完整包。" >&2
    exit 1
  fi
fi

# macOS 上 LWJGL/GLFW 要求 AWT/GL 在「第一线程」运行，必须加 -XstartOnFirstThread，否则闪退；
# Linux 不需要该参数（加了反而无效）。按平台区分。
JVM_OPTS=(--enable-native-access=ALL-UNNAMED)
if [ "$(uname -s)" = "Darwin" ]; then
  JVM_OPTS=(-XstartOnFirstThread "${JVM_OPTS[@]}")
fi

exec "$JAVA_BIN" "${JVM_OPTS[@]}" -jar dalian-dagunzi.jar "$@"

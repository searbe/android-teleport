# Source this to get the Android toolchain on PATH:  . tools/env.sh
export JAVA_HOME="$HOME/.local/opt/jdk21"
export ANDROID_HOME="$HOME/Android/Sdk"
export PATH="$JAVA_HOME/bin:$ANDROID_HOME/cmdline-tools/latest/bin:$ANDROID_HOME/platform-tools:$ANDROID_HOME/build-tools/37.0.0:$PATH"

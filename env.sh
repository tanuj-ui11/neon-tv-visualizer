# Finds the Android SDK and Java. Set ANDROID_HOME or JAVA_HOME yourself to override.
for d in "$ANDROID_HOME" "$ANDROID_SDK_ROOT" "$HOME/Library/Android/sdk" "$HOME/Android/Sdk" /opt/homebrew/share/android-commandlinetools /usr/local/share/android-commandlinetools; do
  [ -n "$d" ] && [ -d "$d/build-tools" ] && SDK=$d && break
done
if [ -z "$JAVA_HOME" ]; then
  for d in /opt/homebrew/opt/openjdk@17 /usr/local/opt/openjdk@17 /usr/lib/jvm/java-17-openjdk*; do [ -x "$d/bin/javac" ] && JAVA_HOME=$d && break; done
fi
[ -n "$JAVA_HOME" ] && export JAVA_HOME && PATH="$JAVA_HOME/bin:$PATH"
javac -version >/dev/null 2>&1 || { echo "Java 17 not found. Install it or set JAVA_HOME."; exit 1; }

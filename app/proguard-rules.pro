# Las rutas de navegación se serializan con kotlinx.serialization
-keepclassmembers @kotlinx.serialization.Serializable class ** { *; }

# ML Kit crea sus registradores por reflexión (constructor vacío): R8 no debe quitarlos
-keep class * implements com.google.firebase.components.ComponentRegistrar { <init>(); }
-keep class com.google.mlkit.**Registrar { <init>(); }

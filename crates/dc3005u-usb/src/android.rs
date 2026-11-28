use std::path::PathBuf;

use jni::{
    JNIEnv, JavaVM,
    objects::{JClass, JObject, JString, JValue},
};

use crate::{Connector, OpenError, Transport, transport::open_android_transport};

pub struct AndroidUsbConnector;

impl Connector for AndroidUsbConnector {
    fn open(&mut self) -> Result<Box<dyn Transport>, OpenError> {
        open_android_transport()
    }
}

pub fn app_files_dir() -> Result<PathBuf, String> {
    with_main_activity(|env, class| {
        let path = env
            .call_static_method(class, "appFilesDir", "()Ljava/lang/String;", &[])
            .and_then(|v| v.l())
            .map_err(|e| format!("读取 Android 应用目录失败: {e}"))?;
        let path = env
            .get_string(&JString::from(path))
            .map_err(|e| format!("读取 Android 应用目录失败: {e}"))?
            .to_string_lossy()
            .into_owned();
        Ok(PathBuf::from(path))
    })
}

pub(crate) fn open_device_fd() -> Result<i32, OpenError> {
    let fd = with_main_activity(|env, class| {
        env.call_static_method(class, "openUsbFd", "()I", &[])
            .and_then(|v| v.i())
            .map_err(|e| format!("Android USB 访问失败: {e}"))
    })
    .map_err(OpenError::Io)?;
    match fd {
        -1 => Err(OpenError::NotFound),
        -2 => Err(OpenError::Permission),
        fd if fd >= 0 => Ok(fd),
        other => Err(OpenError::Io(format!("Android USB 返回无效句柄: {other}"))),
    }
}

fn with_main_activity<T>(
    f: impl for<'local> FnOnce(&mut JNIEnv<'local>, &JClass<'local>) -> Result<T, String>,
) -> Result<T, String> {
    let context = ndk_context::android_context();
    let vm = unsafe { JavaVM::from_raw(context.vm().cast()) }.map_err(|e| format!("获取 Android Java VM 失败: {e}"))?;
    let mut env = vm.attach_current_thread().map_err(|e| format!("连接 Android Java VM 失败: {e}"))?;
    let context = unsafe { JObject::from_raw(context.context().cast()) };
    let loader = env
        .call_method(&context, "getClassLoader", "()Ljava/lang/ClassLoader;", &[])
        .and_then(|v| v.l())
        .map_err(|e| format!("读取 Android 应用类加载器失败: {e}"))?;
    let class_name =
        env.new_string("org.hady.iotpower.MainActivity").map_err(|e| format!("创建 Android 类名失败: {e}"))?;
    let class = env
        .call_method(
            loader,
            "loadClass",
            "(Ljava/lang/String;)Ljava/lang/Class;",
            &[JValue::Object(class_name.as_ref())],
        )
        .and_then(|v| v.l())
        .map_err(|e| format!("加载 Android 应用类失败: {e}"))?;
    f(&mut env, &JClass::from(class))
}

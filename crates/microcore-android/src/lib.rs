//! Test-only Android bridge: local journal and explicit LAN pull.
#![deny(unsafe_code)]

#[cfg(target_os = "android")]
mod catalog_verify_jni;
#[cfg(target_os = "android")]
mod catalog_file_verify_jni;
#[cfg(target_os = "android")]
mod catalog_route_jni;
#[cfg(target_os = "android")]
mod catalog_client_jni;

#[cfg(any(all(test, target_os = "linux"), target_os = "android"))]
mod lab {
    use microcore::{
        device::DeviceIdentity,
        model::{EntityId, EntityRef, NamespaceId, SchemaVersion},
        protocol::{entity_scope, EntityEvent, EventKind, WritePolicy},
        storage::SqliteJournal,
    };
    use std::{error::Error, fmt::Write, path::Path};

    type Result<T> = std::result::Result<T, Box<dyn Error>>;

    pub fn status(state: &Path, append: bool) -> Result<String> {
        let device = DeviceIdentity::load_or_create(state)?;
        let key = device.public_key();
        let subject = EntityRef {
            namespace: NamespaceId::from_bytes([0xf1; 32]).expect("fixed test namespace"),
            entity: EntityId::from_bytes([0xe1; 32]).expect("fixed test entity"),
        };
        let actor = EntityId::from_bytes([0xd1; 32]).expect("fixed test actor");
        let scope = entity_scope(subject);
        let mut db = SqliteJournal::open(state.join("android-lab.sqlite"))?;
        if append {
            let (sequence, previous) = match db.head(&key, &scope)? {
                None => (0, [0; 32]),
                Some((last, id)) => (last.checked_add(1).ok_or("lab sequence exhausted")?, id),
            };
            let event = EntityEvent {
                subject,
                actor,
                kind: EventKind::Change,
                schema: SchemaVersion::new(1).expect("fixed test schema"),
                causes: vec![],
                body: b"microcore-android synthetic diagnostic".to_vec(),
            };
            let event = device
                .sign_entity(&event, sequence, previous)
                .map_err(|e| std::io::Error::other(format!("sign synthetic event: {e:?}")))?;
            let mut policy = WritePolicy::default();
            policy.allow(subject, actor, key, EventKind::Change);
            policy
                .ingest(&mut db, &event)
                .map_err(|e| std::io::Error::other(format!("store synthetic event: {e:?}")))?;
        }

        let mut id = String::with_capacity(64);
        for byte in key.as_bytes() {
            write!(&mut id, "{byte:02x}").expect("formatting into String");
        }
        let count = db
            .head(&key, &scope)?
            .map_or(0, |(sequence, _)| u128::from(sequence) + 1);
        Ok(format!("{id}\n{count}"))
    }

    #[cfg(test)]
    mod tests {
        use super::*;

        #[test]
        fn reopened_sandbox_keeps_key_and_signed_events() {
            let root = tempfile::tempdir().unwrap();
            let a = root.path().join("a");
            let b = root.path().join("b");
            let first = status(&a, false).unwrap();
            let (id, zero) = first.split_once('\n').unwrap();
            assert_eq!(zero, "0");
            assert_ne!(status(&b, false).unwrap(), first);
            assert_eq!(status(&a, true).unwrap(), format!("{id}\n1"));
            assert_eq!(status(&a, false).unwrap(), format!("{id}\n1"));
            assert_eq!(status(&a, true).unwrap(), format!("{id}\n2"));
            assert_eq!(status(&a, false).unwrap(), format!("{id}\n2"));
        }
    }
}

#[cfg(target_os = "android")]
mod bridge {
    use jni::{
        objects::{JClass, JString},
        sys::{jboolean, jstring, JNI_FALSE, JNI_TRUE},
        JNIEnv,
    };
    use std::{path::Path, ptr};

    // The only unchecked operation is publishing the fixed JNI symbol name.
    #[allow(unsafe_code)]
    #[no_mangle]
    pub extern "system" fn Java_org_microcore_genesis_lab_MainActivity_nativeStatus(
        mut env: JNIEnv<'_>,
        _: JClass<'_>,
        directory: JString<'_>,
        append: jboolean,
    ) -> jstring {
        let result = std::panic::catch_unwind(std::panic::AssertUnwindSafe(|| {
            let directory: String = env.get_string(&directory).ok()?.into();
            super::lab::status(Path::new(&directory), append == JNI_TRUE).ok()
        }));
        match result {
            Ok(Some(status)) => env
                .new_string(status)
                .map_or(ptr::null_mut(), JString::into_raw),
            _ => ptr::null_mut(),
        }
    }

    #[allow(unsafe_code)]
    #[no_mangle]
    pub extern "system" fn Java_org_microcore_genesis_lab_MainActivity_nativeExchange(
        mut env: JNIEnv<'_>,
        _: JClass<'_>,
        directory: JString<'_>,
        peer: JString<'_>,
        address: JString<'_>,
        send: jboolean,
    ) -> jstring {
        let result = std::panic::catch_unwind(std::panic::AssertUnwindSafe(|| {
            let directory: String = env.get_string(&directory).ok()?.into();
            let peer: String = env.get_string(&peer).ok()?.into();
            let address: String = env.get_string(&address).ok()?.into();
            if send == JNI_TRUE {
                microcore::lan_trial::send(Path::new(&directory), &peer, &address)
                    .ok()
                    .map(|count| count.to_string())
            } else {
                microcore::lan_trial::pull(Path::new(&directory), &peer, &address)
                    .ok()
                    .map(|count| count.to_string())
            }
        }));
        match result {
            Ok(Some(status)) => env
                .new_string(status)
                .map_or(ptr::null_mut(), JString::into_raw),
            _ => ptr::null_mut(),
        }
    }

    #[allow(unsafe_code)]
    #[no_mangle]
    pub extern "system" fn Java_org_microcore_genesis_lab_OrderLabActivity_nativeOrder(
        mut env: JNIEnv<'_>,
        _: JClass<'_>,
        directory: JString<'_>,
        command: jni::sys::jint,
    ) -> jstring {
        let result = std::panic::catch_unwind(std::panic::AssertUnwindSafe(|| {
            let directory: String = env.get_string(&directory).ok()?.into();
            microcore::lab_orders::run(Path::new(&directory), command).ok()
        }));
        match result {
            Ok(Some(status)) => env
                .new_string(status)
                .map_or(ptr::null_mut(), JString::into_raw),
            _ => ptr::null_mut(),
        }
    }

    #[allow(unsafe_code)]
    #[no_mangle]
    pub extern "system" fn Java_org_microcore_genesis_lab_OrderLabActivity_nativeLanOrder(
        mut env: JNIEnv<'_>,
        _: JClass<'_>,
        directory: JString<'_>,
        peer: JString<'_>,
        route: JString<'_>,
        local: JString<'_>,
        command: jni::sys::jint,
    ) -> jstring {
        let result = std::panic::catch_unwind(std::panic::AssertUnwindSafe(|| {
            let directory: String = env.get_string(&directory).ok()?.into();
            let peer: String = env.get_string(&peer).ok()?.into();
            let route: String = env.get_string(&route).ok()?.into();
            let local: String = env.get_string(&local).ok()?.into();
            if local.is_empty() {
                return None;
            }
            microcore::lan_order::client(Path::new(&directory), &peer, &route, &local, command).ok()
        }));
        match result {
            Ok(Some(status)) => env
                .new_string(status)
                .map_or(ptr::null_mut(), JString::into_raw),
            _ => ptr::null_mut(),
        }
    }

    #[allow(unsafe_code)]
    #[no_mangle]
    pub extern "system" fn Java_org_microcore_genesis_lab_OrderLabActivity_nativeSavedAttemptMs(
        mut env: JNIEnv<'_>,
        _: JClass<'_>,
        directory: JString<'_>,
        peer: JString<'_>,
        local: JString<'_>,
    ) -> jni::sys::jlong {
        std::panic::catch_unwind(std::panic::AssertUnwindSafe(|| {
            let directory: String = env.get_string(&directory).ok()?.into();
            let peer: String = env.get_string(&peer).ok()?.into();
            let local: String = env.get_string(&local).ok()?.into();
            microcore::lan_order::saved_attempt_ms(Path::new(&directory), &peer, &local)
                .ok()
                .flatten()
        }))
        .ok()
        .flatten()
        .unwrap_or(0)
    }

    #[allow(unsafe_code)]
    #[no_mangle]
    pub extern "system" fn Java_org_microcore_genesis_lab_OrderLabActivity_nativeSavedTransfer(
        mut env: JNIEnv<'_>,
        _: JClass<'_>,
        directory: JString<'_>,
        peer: JString<'_>,
        local: JString<'_>,
    ) -> jstring {
        let result = std::panic::catch_unwind(std::panic::AssertUnwindSafe(|| {
            let directory: String = env.get_string(&directory).ok()?.into();
            let peer: String = env.get_string(&peer).ok()?.into();
            let local: String = env.get_string(&local).ok()?.into();
            microcore::lan_order::saved_transfer(Path::new(&directory), &peer, &local).ok()
        }));
        match result {
            Ok(Some(value)) => env.new_string(value).map_or(ptr::null_mut(), JString::into_raw),
            _ => ptr::null_mut(),
        }
    }

    #[allow(unsafe_code)]
    #[no_mangle]
    pub extern "system" fn Java_org_microcore_genesis_lab_MainActivity_nativeSavedLabOrder(
        mut env: JNIEnv<'_>,
        _: JClass<'_>,
        directory: JString<'_>,
        peer: JString<'_>,
        local: JString<'_>,
    ) -> jstring {
        let result = std::panic::catch_unwind(std::panic::AssertUnwindSafe(|| {
            let directory: String = env.get_string(&directory).ok()?.into();
            let peer: String = env.get_string(&peer).ok()?.into();
            let local: String = env.get_string(&local).ok()?.into();
            microcore::lan_order::saved_status(Path::new(&directory), &peer, &local).ok()
        }));
        match result {
            Ok(Some(value)) => env
                .new_string(value)
                .map_or(ptr::null_mut(), JString::into_raw),
            _ => ptr::null_mut(),
        }
    }

    #[allow(unsafe_code)]
    #[no_mangle]
    pub extern "system" fn Java_org_microcore_genesis_lab_OrderLabActivity_nativeRecoverAckRoute(
        mut env: JNIEnv<'_>,
        _: JClass<'_>,
        directory: JString<'_>,
        peer: JString<'_>,
        old: JString<'_>,
        local: JString<'_>,
    ) -> jstring {
        let result = std::panic::catch_unwind(std::panic::AssertUnwindSafe(|| {
            let directory: String = env.get_string(&directory).ok()?.into();
            let peer: String = env.get_string(&peer).ok()?.into();
            let old: String = env.get_string(&old).ok()?.into();
            let local: String = env.get_string(&local).ok()?.into();
            microcore::lan_order::recover_ack_route(Path::new(&directory), &peer, &old, &local).ok()
        }));
        match result {
            Ok(Some((route, _status))) => env
                .new_string(route)
                .map_or(ptr::null_mut(), JString::into_raw),
            _ => ptr::null_mut(),
        }
    }

    #[allow(unsafe_code)]
    #[no_mangle]
    pub extern "system" fn Java_org_microcore_genesis_lab_MainActivity_nativeRecover(
        mut env: JNIEnv<'_>,
        _: JClass<'_>,
        directory: JString<'_>,
        peer: JString<'_>,
        old_route: JString<'_>,
    ) -> jstring {
        let result = std::panic::catch_unwind(std::panic::AssertUnwindSafe(|| {
            let directory: String = env.get_string(&directory).ok()?.into();
            let peer: String = env.get_string(&peer).ok()?.into();
            let old_route: String = env.get_string(&old_route).ok()?.into();
            microcore::lan_trial::recover_route(Path::new(&directory), &peer, &old_route).ok()
        }));
        match result {
            Ok(Some(value)) => env
                .new_string(value)
                .map_or(ptr::null_mut(), JString::into_raw),
            _ => ptr::null_mut(),
        }
    }

    #[allow(unsafe_code)]
    #[no_mangle]
    pub extern "system" fn Java_org_microcore_genesis_lab_MainActivity_nativePair(
        mut env: JNIEnv<'_>,
        _: JClass<'_>,
        directory: JString<'_>,
        peer: JString<'_>,
        address: JString<'_>,
        invitation: JString<'_>,
    ) -> jboolean {
        let result = std::panic::catch_unwind(std::panic::AssertUnwindSafe(|| {
            let directory: String = env.get_string(&directory).ok()?.into();
            let peer: String = env.get_string(&peer).ok()?.into();
            let address: String = env.get_string(&address).ok()?.into();
            let invitation: String = env.get_string(&invitation).ok()?.into();
            microcore::lab_pair::join(Path::new(&directory), &peer, &address, &invitation).ok()
        }));
        if matches!(result, Ok(Some(()))) {
            JNI_TRUE
        } else {
            JNI_FALSE
        }
    }
}

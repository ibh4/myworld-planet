/**
 * MyWorld 本地地球：Three.js + 本地纹理，不依赖任何 CDN 或网络。
 * 与 Android 的交互：Android.onMarkerClick(id) / Android.onError(message) / Android.onReady()
 */
import * as THREE from './vendor/three.module.js';

const canvas = document.getElementById('canvas');
const fallback = document.getElementById('fallback');

function bridge(name, ...args) {
    try {
        if (window.Android && typeof window.Android[name] === 'function') {
            window.Android[name](...args);
        }
    } catch (e) {
        // 桥接失败不应影响渲染
    }
}

window.addEventListener('error', (event) => {
    bridge('onError', 'JS 错误：' + (event.message || '未知'));
});
window.addEventListener('unhandledrejection', (event) => {
    bridge('onError', 'JS Promise 错误：' + (event.reason && event.reason.message ? event.reason.message : '未知'));
});

let renderer;
try {
    renderer = new THREE.WebGLRenderer({
        canvas,
        antialias: true,
        alpha: true,
        powerPreference: 'high-performance',
    });
} catch (error) {
    fallback.style.display = 'flex';
    bridge('onError', String(error && error.message ? error.message : error));
}

if (renderer) {
    boot();
}

function boot() {
    const scene = new THREE.Scene();
    const camera = new THREE.PerspectiveCamera(42, 1, 0.1, 200);
    camera.position.set(0, 0, 3.1);

    renderer.setClearColor(0x000000, 0);
    renderer.setPixelRatio(Math.min(window.devicePixelRatio || 1, 2));

    // 地球组：球体与标记一起旋转，保证标记始终贴合地表。
    const earthGroup = new THREE.Group();
    earthGroup.rotation.x = 0.28;
    earthGroup.rotation.y = -1.9; // 初始朝向东亚
    scene.add(earthGroup);

    const loader = new THREE.TextureLoader();
    loader.setCrossOrigin('anonymous');

    const earthGeometry = new THREE.SphereGeometry(1, 96, 64);
    const earthMaterial = new THREE.MeshPhongMaterial({
        color: 0xffffff,
        specular: 0x1a2a44,
        shininess: 12,
    });
    const earth = new THREE.Mesh(earthGeometry, earthMaterial);
    earthGroup.add(earth);

    loader.load('./textures/earth-blue-marble.jpg', (texture) => {
        texture.colorSpace = THREE.SRGBColorSpace;
        texture.anisotropy = Math.min(8, renderer.capabilities.getMaxAnisotropy());
        earthMaterial.map = texture;
        earthMaterial.needsUpdate = true;
        bridge('onReady');
    }, undefined, () => {
        bridge('onError', '地球贴图加载失败');
    });

    // 地形贴图仅用于轻微起伏，避免过度消耗内存。
    loader.load('./textures/earth-topology.png', (texture) => {
        earthMaterial.bumpMap = texture;
        earthMaterial.bumpScale = 0.015;
        earthMaterial.needsUpdate = true;
    });

    // 大气层：背面渲染 + 简单菲涅尔增强边缘辉光。
    const atmosphereMaterial = new THREE.ShaderMaterial({
        transparent: true,
        blending: THREE.AdditiveBlending,
        side: THREE.BackSide,
        depthWrite: false,
        uniforms: {
            glowColor: { value: new THREE.Color(0x3f8bff) },
        },
        vertexShader: `
            varying vec3 vNormal;
            varying vec3 vPosition;
            void main() {
                vNormal = normalize(normalMatrix * normal);
                vPosition = (modelViewMatrix * vec4(position, 1.0)).xyz;
                gl_Position = projectionMatrix * modelViewMatrix * vec4(position, 1.0);
            }
        `,
        fragmentShader: `
            uniform vec3 glowColor;
            varying vec3 vNormal;
            varying vec3 vPosition;
            void main() {
                vec3 viewDir = normalize(-vPosition);
                float rim = 1.0 - abs(dot(viewDir, normalize(vNormal)));
                float intensity = pow(clamp(rim, 0.0, 1.0), 2.4);
                gl_FragColor = vec4(glowColor, intensity * 0.55);
            }
        `,
    });
    const atmosphere = new THREE.Mesh(new THREE.SphereGeometry(1.055, 64, 48), atmosphereMaterial);
    scene.add(atmosphere);

    scene.add(new THREE.AmbientLight(0xbcd4ff, 0.75));
    const keyLight = new THREE.DirectionalLight(0xffffff, 1.45);
    keyLight.position.set(2.4, 1.4, 2.6);
    scene.add(keyLight);
    const rimLight = new THREE.DirectionalLight(0x4c8dff, 0.5);
    rimLight.position.set(-2.5, -1.2, -1.8);
    scene.add(rimLight);

    // 少量星光；数量克制，避免干扰。
    const starGeometry = new THREE.BufferGeometry();
    const starCount = 420;
    const starPositions = new Float32Array(starCount * 3);
    for (let i = 0; i < starCount; i++) {
        const radius = 18 + Math.random() * 22;
        const theta = Math.random() * Math.PI * 2;
        const phi = Math.acos(2 * Math.random() - 1);
        starPositions[i * 3] = radius * Math.sin(phi) * Math.cos(theta);
        starPositions[i * 3 + 1] = radius * Math.cos(phi);
        starPositions[i * 3 + 2] = radius * Math.sin(phi) * Math.sin(theta);
    }
    starGeometry.setAttribute('position', new THREE.BufferAttribute(starPositions, 3));
    const starMaterial = new THREE.PointsMaterial({
        color: 0x6f7a6c,
        size: 0.06,
        transparent: true,
        opacity: 0.18,
        sizeAttenuation: true,
        depthWrite: false,
    });
    const stars = new THREE.Points(starGeometry, starMaterial);
    // 浅色纸感主题下不展示星点，避免浅色地球卡内出现深色噪点。
    stars.visible = false;
    scene.add(stars);

    // 标记组
    const markerGroup = new THREE.Group();
    earthGroup.add(markerGroup);
    const markerMeshes = [];
    let markerData = [];

    const haloTexture = buildHaloTexture();
    const ringTexture = buildRingTexture();
    const ripples = [];

    function buildHaloTexture() {
        const size = 128;
        const canvas2d = document.createElement('canvas');
        canvas2d.width = size;
        canvas2d.height = size;
        const ctx = canvas2d.getContext('2d');
        const gradient = ctx.createRadialGradient(size / 2, size / 2, 0, size / 2, size / 2, size / 2);
        gradient.addColorStop(0, 'rgba(255,255,255,0.95)');
        gradient.addColorStop(0.35, 'rgba(255,255,255,0.42)');
        gradient.addColorStop(1, 'rgba(255,255,255,0)');
        ctx.fillStyle = gradient;
        ctx.fillRect(0, 0, size, size);
        const texture = new THREE.CanvasTexture(canvas2d);
        texture.colorSpace = THREE.SRGBColorSpace;
        return texture;
    }

    /** 一次性扩散环：浅色主题下用品牌绿，点击地点时只扩散一圈。 */
    function buildRingTexture() {
        const size = 128;
        const canvas2d = document.createElement('canvas');
        canvas2d.width = size;
        canvas2d.height = size;
        const ctx = canvas2d.getContext('2d');
        ctx.clearRect(0, 0, size, size);
        const gradient = ctx.createRadialGradient(size / 2, size / 2, 24, size / 2, size / 2, 62);
        gradient.addColorStop(0, 'rgba(23,107,77,0)');
        gradient.addColorStop(0.62, 'rgba(23,107,77,0.85)');
        gradient.addColorStop(1, 'rgba(23,107,77,0)');
        ctx.fillStyle = gradient;
        ctx.beginPath();
        ctx.arc(size / 2, size / 2, 62, 0, Math.PI * 2);
        ctx.fill();
        const texture = new THREE.CanvasTexture(canvas2d);
        texture.colorSpace = THREE.SRGBColorSpace;
        return texture;
    }

    function spawnRipple(lat, lon) {
        const sprite = new THREE.Sprite(
            new THREE.SpriteMaterial({
                map: ringTexture,
                color: 0x176b4d,
                transparent: true,
                opacity: 0.95,
                depthWrite: false,
                depthTest: false,
            })
        );
        sprite.position.copy(latLonToVector3(lat, lon, 1.03));
        sprite.scale.setScalar(0.06);
        markerGroup.add(sprite);
        ripples.push({ sprite, start: performance.now(), duration: 620 });
    }

    function latLonToVector3(lat, lon, radius) {
        const phi = (90 - lat) * Math.PI / 180;
        const theta = (lon + 180) * Math.PI / 180;
        return new THREE.Vector3(
            -radius * Math.sin(phi) * Math.cos(theta),
            radius * Math.cos(phi),
            radius * Math.sin(phi) * Math.sin(theta)
        );
    }

    function clearMarkers() {
        ripples.length = 0;
        markerMeshes.forEach((mesh) => {
            mesh.geometry.dispose();
            if (mesh.material) mesh.material.dispose();
        });
        markerMeshes.length = 0;
        while (markerGroup.children.length > 0) {
            const child = markerGroup.children.pop();
            if (child.material && child.material.map && child.material.map !== haloTexture) {
                child.material.map.dispose();
            }
            if (child.material) child.material.dispose();
            if (child.geometry) child.geometry.dispose();
        }
    }

    window.setMarkers = function (json) {
        try {
            const data = typeof json === 'string' ? JSON.parse(json) : json;
            if (!Array.isArray(data)) return;
            markerData = data.filter((item) =>
                Number.isFinite(item.lat) && Number.isFinite(item.lon) &&
                item.lat >= -90 && item.lat <= 90 && item.lon >= -180 && item.lon <= 180
            );
            clearMarkers();
            markerData.forEach((marker) => {
                const position = latLonToVector3(marker.lat, marker.lon, 1.012);
                const color = new THREE.Color(marker.color || '#4ED6C8');
                const scale = marker.count > 1 ? Math.min(1.9, 1 + Math.log(marker.count) * 0.35) : 1;

                const dot = new THREE.Mesh(
                    new THREE.SphereGeometry(0.014 * scale, 16, 16),
                    new THREE.MeshBasicMaterial({ color })
                );
                dot.position.copy(position);
                dot.userData.eventId = marker.id;
                dot.userData.label = marker.label || '';
                markerGroup.add(dot);
                markerMeshes.push(dot);

                const halo = new THREE.Sprite(
                    new THREE.SpriteMaterial({
                        map: haloTexture,
                        color,
                        transparent: true,
                        opacity: 0.42,
                        blending: THREE.AdditiveBlending,
                        depthWrite: false,
                    })
                );
                halo.position.copy(position);
                halo.scale.setScalar(0.1 * scale);
                halo.userData.baseScale = 0.1 * scale;
                halo.userData.baseOpacity = 0.42;
                halo.userData.eventId = marker.id;
                halo.userData.phase = Math.random() * Math.PI * 2;
                markerGroup.add(halo);
            });
        } catch (error) {
            bridge('onError', '标记数据解析失败');
        }
    };

    window.setPaused = function (paused) {
        allowedToRender = !paused;
    };

    window.setQuality = function (high) {
        renderer.setPixelRatio(high
            ? Math.min(window.devicePixelRatio || 1, 2)
            : Math.min(window.devicePixelRatio || 1, 1));
        stars.visible = false;
    };

    // ---------------- 交互 ----------------
    let autoRotate = true;
    let lastInteraction = 0;
    let allowedToRender = true;
    let pointerDown = false;
    let lastX = 0;
    let lastY = 0;
    let downX = 0;
    let downY = 0;
    let moved = false;
    let pinchStart = 0;
    const activePointers = new Map();

    function markInteraction() {
        autoRotate = false;
        lastInteraction = performance.now();
    }

    let focusTween = null;
    let rotationLocked = false;

    window.setAutoRotate = function (enabled) {
        rotationLocked = !enabled;
        autoRotate = !!enabled;
        if (!enabled) lastInteraction = performance.now();
    };

    /** 选中地点：扩散一圈，并把该点平滑转到镜头正面偏上。 */
    window.focusMarker = function (id) {
        const marker = markerData.find((item) => String(item.id) === String(id));
        if (!marker) return;
        spawnRipple(marker.lat, marker.lon);
        rotationLocked = true;
        autoRotate = false;
        lastInteraction = performance.now();
        const local = latLonToVector3(marker.lat, marker.lon, 1).normalize();
        const target = new THREE.Vector3(0, 0.34, 0.95).normalize();
        const to = new THREE.Quaternion().setFromUnitVectors(local, target);
        focusTween = {
            from: earthGroup.quaternion.clone(),
            to,
            start: performance.now(),
            duration: 260,
        };
    };

    canvas.addEventListener('pointerdown', (event) => {
        focusTween = null;
        activePointers.set(event.pointerId, { x: event.clientX, y: event.clientY });
        if (activePointers.size === 1) {
            pointerDown = true;
            moved = false;
            lastX = event.clientX;
            lastY = event.clientY;
            downX = event.clientX;
            downY = event.clientY;
        } else if (activePointers.size === 2) {
            const points = [...activePointers.values()];
            pinchStart = Math.hypot(points[0].x - points[1].x, points[0].y - points[1].y);
        }
        markInteraction();
    });

    canvas.addEventListener('pointermove', (event) => {
        if (!activePointers.has(event.pointerId)) return;
        activePointers.set(event.pointerId, { x: event.clientX, y: event.clientY });

        if (activePointers.size === 2) {
            const points = [...activePointers.values()];
            const distance = Math.hypot(points[0].x - points[1].x, points[0].y - points[1].y);
            if (pinchStart > 0) {
                const zoom = pinchStart / Math.max(distance, 1);
                camera.position.z = THREE.MathUtils.clamp(camera.position.z * (0.98 + (zoom - 1) * 0.35), 1.55, 5.2);
            }
            pinchStart = distance;
            moved = true;
            return;
        }

        if (!pointerDown) return;
        const dx = event.clientX - lastX;
        const dy = event.clientY - lastY;
        if (Math.hypot(event.clientX - downX, event.clientY - downY) > 6) {
            moved = true;
        }
        earthGroup.rotation.y += dx * 0.0055;
        earthGroup.rotation.x = THREE.MathUtils.clamp(
            earthGroup.rotation.x + dy * 0.0045, -1.15, 1.15
        );
        lastX = event.clientX;
        lastY = event.clientY;
        markInteraction();
    });

    function endPointer(event) {
        const wasSingle = activePointers.size === 1;
        activePointers.delete(event.pointerId);
        if (activePointers.size < 2) pinchStart = 0;
        if (wasSingle) {
            pointerDown = false;
            if (!moved) pickMarker(event.clientX, event.clientY);
        }
        markInteraction();
    }

    canvas.addEventListener('pointerup', endPointer);
    canvas.addEventListener('pointercancel', endPointer);
    canvas.addEventListener('pointerleave', (event) => {
        if (pointerDown) endPointer(event);
    });

    canvas.addEventListener('wheel', (event) => {
        event.preventDefault();
        camera.position.z = THREE.MathUtils.clamp(camera.position.z + event.deltaY * 0.0015, 1.55, 5.2);
        markInteraction();
    }, { passive: false });

    const raycaster = new THREE.Raycaster();
    const pointerVector = new THREE.Vector2();

    function pickMarker(clientX, clientY) {
        const rect = canvas.getBoundingClientRect();
        pointerVector.x = ((clientX - rect.left) / rect.width) * 2 - 1;
        pointerVector.y = -(((clientY - rect.top) / rect.height) * 2 - 1);
        raycaster.setFromCamera(pointerVector, camera);
        const intersections = raycaster.intersectObjects(markerMeshes, false);
        if (intersections.length > 0) {
            const id = intersections[0].object.userData.eventId;
            if (id) bridge('onMarkerClick', String(id));
        }
    }

    function resize() {
        const width = canvas.clientWidth || window.innerWidth;
        const height = canvas.clientHeight || window.innerHeight;
        renderer.setSize(width, height, false);
        camera.aspect = width / Math.max(height, 1);
        camera.updateProjectionMatrix();
    }
    window.addEventListener('resize', resize);
    resize();

    // ---------------- 渲染循环（限制 30fps） ----------------
    let lastFrame = 0;
    let haloTime = 0;
    const globePos = new THREE.Vector3();
    const globeNormal = new THREE.Vector3();
    const globeView = new THREE.Vector3();

    function animate(time) {
        requestAnimationFrame(animate);
        if (!allowedToRender) return;
        const delta = time - lastFrame;
        if (delta < 1000 / 30) return;
        lastFrame = time;

        if (focusTween) {
            const t = Math.min(1, (time - focusTween.start) / focusTween.duration);
            const eased = 1 - Math.pow(1 - t, 3);
            earthGroup.quaternion.copy(focusTween.from).slerp(focusTween.to, eased);
            if (t >= 1) focusTween = null;
        }

        if (!rotationLocked && !autoRotate && performance.now() - lastInteraction > 4000 && !pointerDown) {
            autoRotate = true;
        }
        if (autoRotate) {
            earthGroup.rotation.y += 0.0016 * (delta / (1000 / 30));
        }
        stars.rotation.y += 0.00005;

        for (let i = ripples.length - 1; i >= 0; i--) {
            const ripple = ripples[i];
            const t = Math.min(1, (time - ripple.start) / ripple.duration);
            const eased = 1 - Math.pow(1 - t, 2);
            ripple.sprite.scale.setScalar(0.06 + 0.24 * eased);
            ripple.sprite.material.opacity = 0.95 * (1 - t);
            if (t >= 1) {
                markerGroup.remove(ripple.sprite);
                ripple.sprite.material.dispose();
                ripples.splice(i, 1);
            }
        }

        haloTime += delta;
        earthGroup.updateMatrixWorld(true);
        markerGroup.children.forEach((child) => {
            if (child.isSprite && child.userData.baseScale) {
                const pulse = 1 + Math.sin(haloTime * 0.0022 + child.userData.phase) * 0.08;
                child.scale.setScalar(child.userData.baseScale * pulse);
            }
            if (child.isSprite && child.userData.baseOpacity != null) {
                // 光晕在地球侧缘附近淡出，避免背面光斑越过球体轮廓露出来。
                child.getWorldPosition(globePos);
                globeNormal.copy(globePos).normalize();
                globeView.copy(camera.position).sub(globePos).normalize();
                const facing = globeNormal.dot(globeView);
                const fade = THREE.MathUtils.smoothstep(facing, 0.03, 0.32);
                child.material.opacity = child.userData.baseOpacity * fade;
                child.visible = facing > -0.02;
            }
        });

        renderer.render(scene, camera);
    }
    requestAnimationFrame(animate);

    canvas.addEventListener('webglcontextlost', (event) => {
        event.preventDefault();
        bridge('onError', 'WebGL 上下文丢失');
    });
}

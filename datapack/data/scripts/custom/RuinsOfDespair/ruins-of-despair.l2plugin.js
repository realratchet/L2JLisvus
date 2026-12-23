export default function main() {
    const segments = 128;
    const timeTransition = 5000;
    const vertices = new Float32Array((segments + 1) * 2 * 3);
    const uv = new Float32Array((segments + 1) * 2 * 2);
    const indices = [];

    for (let column = 0; column <= segments; column++) {
        const angle = column / segments * Math.PI * 2;
        const x = Math.cos(angle), y = Math.sin(angle), index = column * 2;
        vertices.set([x, y, -0.2, x, y, 1], index * 3);
        uv.set([column / segments, 0, column / segments, 1], index * 2);

        if (column < segments)
            indices.push(index, index + 2, index + 1, index + 1, index + 2, index + 3);
    }

    const wall = {
        key: "despair-wall",
        vertices, uv, indices: new Uint16Array(indices),
        renderOrder: 20, transparent: true, depthWrite: false, side: "double",
        timeUniform: "time",
        uniforms: { tint: { color: 0xa61020 }, repeatUV: [24, 12], oscillation: [0.1, 0.05] },
        texture: { path: "FX_E_T.WaterSurfaceSet.Water02", uniform: "pattern", readyUniform: "textured", repeat: true },
        vertexShader: `
            varying vec3 vLocal;
            varying vec2 vUV;
            varying vec3 vWorld;
            void main() {
                vLocal = position;
                vUV = uv;
                vWorld = (modelMatrix * vec4(position, 1.0)).xyz;
                gl_Position = projectionMatrix * viewMatrix * vec4(vWorld, 1.0);
            }
        `,
        fragmentShader: `
            uniform vec3 tint;
            uniform float time;
            uniform bool textured;
            uniform sampler2D pattern;
            uniform vec2 repeatUV;
            uniform vec2 oscillation;
            varying vec3 vLocal;
            varying vec2 vUV;
            varying vec3 vWorld;
            void main() {
                vec3 normal = normalize(vec3(vLocal.xy, 0.0));
                float facing = abs(dot(normal, normalize(cameraPosition - vWorld)));
                float rim = pow(1.0 - facing, 3.0);
                float band = exp(-abs(vLocal.z - 0.045) * 55.0);
                float angle = atan(vLocal.y, vLocal.x);
                float wave = pow(0.5 + 0.5 * sin(vLocal.z * 50.0 - time * 1.5 + sin(angle * 12.0)), 12.0);
                float alpha = min(0.58, 0.055 + rim * 0.18 + band * 0.32 + wave * 0.075);
                if (textured) {
                    vec2 uv = vUV * repeatUV + oscillation.y * sin(time * oscillation.x * 6.2831853 + 0.6283185);
                    vec4 texel = texture2D(pattern, uv);
                    float light = dot(texel.rgb, vec3(0.299, 0.587, 0.114));
                    alpha = clamp(0.10 + rim * 0.14 + max(light, texel.a) * 0.42 + band * 0.22, 0.0, 0.70);
                    gl_FragColor = vec4(tint * (0.65 + light * 0.8), alpha);
                } else {
                    gl_FragColor = vec4(tint, alpha);
                }
                gl_FragColor.a *= 1.0 - smoothstep(0.85, 1.0, vLocal.z);
                #include <tonemapping_fragment>
                #include <colorspace_fragment>
            }
        `
    };

    function movementBoundary(center, radii) {
        const [cx, cy] = center, [rx, ry] = radii;
        const planes = [];
        for (let i = 0; i < segments; i++) {
            const a = i / segments * Math.PI * 2, b = (i + 1) / segments * Math.PI * 2;
            const x = cx + rx * Math.cos(a), y = cy + ry * Math.sin(a);
            const dx = cx + rx * Math.cos(b) - x, dy = cy + ry * Math.sin(b) - y;
            const length = Math.hypot(dx, dy), nx = -dy / length, ny = dx / length;
            planes.push([nx, ny, nx * x + ny * y]);
        }

        return { planes, padding: 25 };
    }

    function clock(seconds) {
        return String(Math.floor(seconds / 60)).padStart(2, "0") + ":" + String(Math.floor(seconds % 60)).padStart(2, "0");
    }

    const gold = 0xffd969, red = 0xff9191, green = 0xa2ffab, muted = 0xb2becf;

    function panel(lines, participating = false) {
        return {
            title: "Ruins of Despair", width: 300,
            icon: "L2UI_CH3.SystemMenuWnd.systemicon4", iconSize: 36, lines,
            buttons: participating ? [{ label: "Leave arena", command: ".despair leave" }] : []
        };
    }

    function handle(event, state, api, payload) {
        if (event !== "serverEvent" || payload.topic !== "ruinsOfDespair") return;

        const data = payload.data;
        if (!data) {
            api.present(null);
            return;
        }

        if (data.phase === "SUNRISE") {
            const lines = [{ text: "Sunrise", heading: true, color: green }, data.survived ? "You survived the night!" : "The sun has risen."];
            if (Number.isFinite(data.totalWaves) && data.totalWaves > 0) lines.push(data.totalWaves + "/" + data.totalWaves + " waves cleared");
            if (Number.isFinite(data.medianLevel) && data.medianLevel > 0) lines.push("Median level: " + data.medianLevel);
            api.present({
                panel: panel(lines),
                environment: { timeOfDay: 6, transitionMs: timeTransition }
            });
            return;
        }

        const { phase, seconds, wave, totalWaves, remaining, survivors, ranking, center, radius, radii, locked, timeOfDay, medianLevel, participating } = data;
        const scale = radii ?? [radius, radius, radius];
        const time = clock(seconds);
        const waveLabel = number => Number.isFinite(totalWaves) && totalWaves > 0 ? number + "/" + totalWaves : String(number);
        const lines = [];
        if (phase === "OPT_OUT") {
            lines.push({ text: "Preparation", heading: true, color: gold }, { text: "Arena closes in " + time, color: gold });
            if (Number.isFinite(totalWaves) && totalWaves > 0) lines.push(totalWaves + " waves until sunrise");
        } else if (phase === "COUNTDOWN") {
            lines.push({ text: "Wave " + waveLabel(wave + 1), heading: true, color: gold }, { text: "Begins in " + time, color: gold });
        } else {
            lines.push({ text: "Wave " + waveLabel(wave), heading: true, color: gold }, { text: remaining + " undead remaining", color: red });
        }
        lines.push({ text: survivors + " survivors", color: green });
        if (Number.isFinite(medianLevel) && medianLevel > 0)
            lines.push({ text: "Median level: " + medianLevel, color: muted });
        if (phase === "WAVE" && ranking.length) {
            lines.push({ text: "Damage ranking", heading: true });
            ranking.forEach((entry, index) => lines.push({ text: (index + 1) + ". " + entry.name + "  " + entry.damage.toLocaleString(), color: index === 0 ? gold : undefined }));
        }

        api.present({
            mesh: { ...(state.presentationMesh === wall.key ? { key: wall.key } : wall), position: center, scale },
            panel: panel(lines, participating === true),
            movement: locked ? movementBoundary(center, scale) : null,
            environment: { timeOfDay: Number.isFinite(timeOfDay) ? timeOfDay : 0, moonTint: 0xff3030, transitionMs: timeTransition }
        });
    }

    return { id: "ruins-of-despair", name: "Ruins of Despair", version: 1, presentation: true, defaultEnabled: false, events: ["serverEvent"], handle };
}

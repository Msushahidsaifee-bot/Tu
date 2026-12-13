package com.example.data

import com.example.model.ProjectTemplate

object ProjectTemplates {

    fun filesForTemplate(template: ProjectTemplate, projectName: String): Map<String, String> {
        val safeTitle = projectName.ifBlank { "My Website" }
        return when (template) {
            ProjectTemplate.BASE_HTML, ProjectTemplate.MORE -> mapOf(
                "index.html" to """<!doctype html>
<html>
    <head>
        <meta charset="UTF-8">
        <meta name="viewport" id="viewport" content="width=device-width, initial-scale=1">
        <link rel="shortcut icon" href="favicon.png" type="image/x-icon">
        <title>$safeTitle</title>
        <link rel="stylesheet" href="css/style.css">
    </head>
    <body>
        <h1>$safeTitle</h1>
        <div>
            Hello World!
        </div>
        <script src="js/app.js"></script>
    </body>
</html>
""",
                "css/style.css" to """* {
    box-sizing: border-box;
}

body {
    font-family: system-ui, -apple-system, sans-serif;
    margin: 24px;
    line-height: 1.6;
    color: #0f172a;
    background: #ffffff;
}

h1 {
    margin-bottom: 12px;
}
""",
                "js/app.js" to """console.log("$safeTitle loaded successfully!");
"""
            )

            ProjectTemplate.PHP -> mapOf(
                "index.php" to """<!doctype html>
<html lang="en">
    <head>
        <meta charset="UTF-8">
        <meta name="viewport" content="width=device-width, initial-scale=1.0">
        <link rel="shortcut icon" href="favicon.png" type="image/x-icon">
        <title>$safeTitle - PHP</title>
        <style>
            body { font-family: system-ui, sans-serif; margin: 24px; background: #f8fafc; color: #0f172a; }
            .card { background: #fff; border: 1px solid #e2e8f0; border-radius: 12px; padding: 20px; max-width: 560px; }
            .badge { display: inline-block; background: #10b981; color: #fff; padding: 4px 10px; border-radius: 999px; font-size: 12px; font-weight: 600; }
            input, button { padding: 8px 12px; border-radius: 8px; border: 1px solid #cbd5e1; margin-top: 8px; }
            button { background: #059669; color: #fff; border: none; cursor: pointer; }
        </style>
    </head>
    <body>
        <div class="card">
            <span class="badge">PHP <?php echo phpversion(); ?></span>
            <h1>$safeTitle</h1>
            <?php
                ${'$'}visitor = ${'$'}_GET['name'] ?? 'Developer';
                ${'$'}time = date('Y-m-d H:i:s');
                echo "<p>Welcome, <strong>" . htmlspecialchars(${'$'}visitor) . "</strong>!</p>";
                echo "<p>Server Time: <code>${'$'}time</code></p>";
            ?>
            <form method="get">
                <input type="text" name="name" placeholder="Enter your name" value="<?php echo htmlspecialchars(${'$'}visitor); ?>" />
                <button type="submit">Greet</button>
            </form>
        </div>
    </body>
</html>
"""
            )

            ProjectTemplate.BOOTSTRAP -> mapOf(
                "index.html" to """<!doctype html>
<html lang="en">
<head>
    <meta charset="UTF-8">
    <meta name="viewport" content="width=device-width, initial-scale=1">
    <link rel="shortcut icon" href="favicon.png" type="image/x-icon">
    <title>$safeTitle - Bootstrap</title>
    <link rel="stylesheet" href="bootstrap.min.css">
</head>
<body class="bg-light">
    <nav class="navbar bg-dark text-white px-3 py-3 mb-4">
        <div class="container d-flex justify-content-between align-items-center">
            <span class="fw-bold fs-5">$safeTitle</span>
            <span class="badge bg-success">Bootstrap Grid</span>
        </div>
    </nav>
    <main class="container">
        <div class="row g-3">
            <div class="col-md-6">
                <div class="card p-4 shadow-sm">
                    <h2 class="h5">Responsive Card 1</h2>
                    <p class="text-muted">Edit index.html and bootstrap.min.css locally with instant preview.</p>
                    <button class="btn btn-primary" onclick="alert('Bootstrap action clicked!')">Get Started</button>
                </div>
            </div>
            <div class="col-md-6">
                <div class="card p-4 shadow-sm">
                    <h2 class="h5">Responsive Card 2</h2>
                    <p class="text-muted">Works 100% offline inside WebForge local server.</p>
                    <button class="btn btn-outline-dark" onclick="console.log('Secondary clicked')">Log Event</button>
                </div>
            </div>
        </div>
    </main>
</body>
</html>
""",
                "bootstrap.min.css" to """*,*::before,*::after{box-sizing:border-box}
body{margin:0;font-family:system-ui,-apple-system,sans-serif;line-height:1.5;color:#212529}
.bg-light{background:#f8f9fa}.bg-dark{background:#212529}.bg-success{background:#198754;color:#fff}
.text-white{color:#fff}.text-muted{color:#6c757d}
.container{width:100%;max-width:960px;margin:0 auto;padding:0 16px}
.row{display:flex;flex-wrap:wrap;margin:-8px}.g-3>*{padding:8px}
.col-md-6{flex:0 0 100%;max-width:100%}@media(min-width:768px){.col-md-6{flex:0 0 50%;max-width:50%}}
.card{background:#fff;border:1px solid #dee2e6;border-radius:10px}
.shadow-sm{box-shadow:0 2px 8px rgba(0,0,0,.06)}
.p-4{padding:24px}.px-3{padding-left:16px;padding-right:16px}.py-3{padding-top:16px;padding-bottom:16px}.mb-4{margin-bottom:24px}
.d-flex{display:flex}.justify-content-between{justify-content:space-between}.align-items-center{align-items:center}
.fw-bold{font-weight:700}.fs-5{font-size:1.25rem}.h5{font-size:1.2rem;margin:0 0 8px}
.badge{padding:4px 10px;border-radius:999px;font-size:.75rem;font-weight:600}
.btn{display:inline-block;padding:8px 16px;border-radius:8px;font-weight:500;cursor:pointer;border:1px solid transparent}
.btn-primary{background:#0d6efd;color:#fff}.btn-outline-dark{background:transparent;border-color:#212529;color:#212529}
"""
            )

            ProjectTemplate.MDUI -> mapOf(
                "index.html" to """<!doctype html>
<html lang="en">
<head>
    <meta charset="UTF-8">
    <meta name="viewport" content="width=device-width, initial-scale=1">
    <link rel="shortcut icon" href="favicon.png" type="image/x-icon">
    <title>$safeTitle - Material UI</title>
    <link rel="stylesheet" href="mdui.css">
</head>
<body>
    <header class="mdui-appbar">
        <span>$safeTitle</span>
        <span class="mdui-chip">Material Design</span>
    </header>
    <main class="mdui-container">
        <div class="mdui-card">
            <h2>Material Surface</h2>
            <p>Clean elevation, ripple-like buttons, and responsive spacing ready out of the box.</p>
            <button class="mdui-btn" onclick="addTap()">TAP COUNTER: <span id="cnt">0</span></button>
        </div>
    </main>
    <script>
        let count = 0;
        function addTap() {
            count++;
            document.getElementById('cnt').textContent = count;
            console.log('Material button tap #' + count);
        }
    </script>
</body>
</html>
""",
                "mdui.css" to """body { margin: 0; font-family: Roboto, system-ui, sans-serif; background: #eef2f6; color: #1e293b; }
.mdui-appbar { background: #059669; color: #fff; padding: 16px 20px; display: flex; justify-content: space-between; align-items: center; font-weight: 600; font-size: 18px; box-shadow: 0 2px 6px rgba(0,0,0,.15); }
.mdui-chip { background: rgba(255,255,255,.2); padding: 4px 10px; border-radius: 999px; font-size: 12px; }
.mdui-container { max-width: 720px; margin: 24px auto; padding: 0 16px; }
.mdui-card { background: #fff; border-radius: 16px; padding: 24px; box-shadow: 0 4px 14px rgba(15,23,42,.08); }
.mdui-btn { background: #059669; color: #fff; border: none; border-radius: 999px; padding: 12px 22px; font-weight: 600; cursor: pointer; box-shadow: 0 2px 6px rgba(5,150,105,.35); }
"""
            )

            ProjectTemplate.VUE3 -> mapOf(
                "index.html" to """<!doctype html>
<html lang="en">
<head>
    <meta charset="UTF-8">
    <meta name="viewport" content="width=device-width, initial-scale=1">
    <link rel="shortcut icon" href="favicon.png" type="image/x-icon">
    <title>$safeTitle - Vue 3</title>
    <style>
        body { font-family: system-ui, sans-serif; background: #0f172a; color: #f8fafc; margin: 0; padding: 24px; }
        .app-box { max-width: 520px; margin: 24px auto; background: #1e293b; border-radius: 16px; padding: 24px; border: 1px solid #334155; }
        .vue-tag { color: #42b883; font-weight: 700; }
        input { width: 100%; padding: 10px 12px; border-radius: 8px; border: 1px solid #475569; background: #0f172a; color: #fff; margin: 12px 0; box-sizing: border-box; }
        button { background: #42b883; color: #052e16; border: none; padding: 10px 16px; border-radius: 8px; font-weight: 700; cursor: pointer; }
        ul { padding-left: 18px; }
    </style>
</head>
<body>
    <div id="app" class="app-box">
        <div class="vue-tag">Reactive Component Starter</div>
        <h1 id="title">$safeTitle</h1>
        <input id="taskInput" placeholder="Add a reactive item..." />
        <button onclick="addItem()">Add Item</button>
        <ul id="list"></ul>
    </div>
    <script>
        const state = new Proxy({ items: ['Build UI', 'Test on Local Server'] }, {
            set(target, prop, val) { target[prop] = val; render(); return true; }
        });
        function render() {
            const ul = document.getElementById('list');
            ul.innerHTML = state.items.map(i => '<li>' + i + '</li>').join('');
        }
        function addItem() {
            const input = document.getElementById('taskInput');
            if (!input.value.trim()) return;
            state.items = [...state.items, input.value.trim()];
            input.value = '';
        }
        render();
    </script>
</body>
</html>
"""
            )

            ProjectTemplate.THREE_JS -> mapOf(
                "index.html" to """<!doctype html>
<html lang="en">
<head>
    <meta charset="UTF-8">
    <meta name="viewport" content="width=device-width, initial-scale=1">
    <link rel="shortcut icon" href="favicon.png" type="image/x-icon">
    <title>$safeTitle - 3D Canvas</title>
    <style>
        html, body { margin: 0; padding: 0; overflow: hidden; background: #090d16; color: #e2e8f0; font-family: system-ui, sans-serif; }
        #hud { position: fixed; top: 16px; left: 16px; background: rgba(15,23,42,.75); padding: 10px 14px; border-radius: 10px; border: 1px solid #334155; }
        canvas { display: block; width: 100vw; height: 100vh; }
    </style>
</head>
<body>
    <div id="hud"><strong>$safeTitle</strong> — 3D Wireframe Cube</div>
    <canvas id="scene"></canvas>
    <script>
        const canvas = document.getElementById('scene');
        const ctx = canvas.getContext('2d');
        function resize() { canvas.width = innerWidth; canvas.height = innerHeight; }
        addEventListener('resize', resize); resize();
        const pts = [[-1,-1,-1],[1,-1,-1],[1,1,-1],[-1,1,-1],[-1,-1,1],[1,-1,1],[1,1,1],[-1,1,1]];
        const edges = [[0,1],[1,2],[2,3],[3,0],[4,5],[5,6],[6,7],[7,4],[0,4],[1,5],[2,6],[3,7]];
        let angle = 0;
        function draw() {
            ctx.fillStyle = '#090d16';
            ctx.fillRect(0, 0, canvas.width, canvas.height);
            angle += 0.02;
            const proj = pts.map(([x,y,z]) => {
                const rx = x * Math.cos(angle) - z * Math.sin(angle);
                const rz = x * Math.sin(angle) + z * Math.cos(angle);
                const ry = y * Math.cos(angle * 0.7) - rz * Math.sin(angle * 0.7);
                const zz = y * Math.sin(angle * 0.7) + rz * Math.cos(angle * 0.7) + 4;
                const scale = Math.min(canvas.width, canvas.height) * 0.55 / zz;
                return [canvas.width / 2 + rx * scale, canvas.height / 2 + ry * scale];
            });
            ctx.strokeStyle = '#10b981';
            ctx.lineWidth = 2.5;
            edges.forEach(([a,b]) => {
                ctx.beginPath(); ctx.moveTo(proj[a][0], proj[a][1]); ctx.lineTo(proj[b][0], proj[b][1]); ctx.stroke();
            });
            requestAnimationFrame(draw);
        }
        draw();
    </script>
</body>
</html>
"""
            )
        }
    }
}

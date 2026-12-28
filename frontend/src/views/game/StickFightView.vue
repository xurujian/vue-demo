<script setup>
import { computed, onBeforeUnmount, onMounted, ref } from 'vue'

const canvasRef = ref(null)
const started = ref(false)
const won = ref(false)
const lost = ref(false)
const combo = ref(0)
const roundText = ref('按 A D 移动，W 跳跃，J 攻击，K 重击')

const playerHealth = ref(100)
const enemyHealth = ref(100)
let canvas = null
let context = null
let animationId = 0
let lastTime = 0
let comboTimeout = 0

const player = { x: 170, y: 0, vx: 0, vy: 0, facing: 1, attacking: 0, hurt: 0 }
const enemy = { x: 630, y: 0, vx: 0, vy: 0, facing: -1, attacking: 0, hurt: 0 }
const keys = new Set()
const particles = []

const healthLabel = computed(() => `${Math.ceil(playerHealth.value)} : ${Math.ceil(enemyHealth.value)}`)

function resizeCanvas() {
  if (!canvas) return
  const ratio = Math.min(window.devicePixelRatio || 1, 2)
  const rect = canvas.getBoundingClientRect()
  canvas.width = Math.round(rect.width * ratio)
  canvas.height = Math.round(rect.height * ratio)
  context.setTransform(ratio, 0, 0, ratio, 0, 0)
}

function resetRound() {
  started.value = true
  won.value = false
  lost.value = false
  combo.value = 0
  playerHealth.value = 100
  enemyHealth.value = 100
  player.x = 170
  enemy.x = 630
  player.y = 0
  enemy.y = 0
  player.vx = 0
  enemy.vx = 0
  player.vy = 0
  enemy.vy = 0
  player.attacking = 0
  enemy.attacking = 0
  player.hurt = 0
  enemy.hurt = 0
  roundText.value = '决斗开始！'
}

function keyDown(event) {
  const key = event.key.toLowerCase()
  if (['a', 'd', 'w', 'j', 'k', 'arrowleft', 'arrowright', 'arrowup'].includes(key)) {
    event.preventDefault?.()
  }
  keys.add(key)
  if (key === 'w' || key === 'arrowup') jump(player)
  if (key === 'j') attack(false)
  if (key === 'k') attack(true)
}

function keyUp(event) {
  keys.delete(event.key.toLowerCase())
}

function jump(fighter) {
  if (!started.value || lost.value || won.value) return
  if (fighter.y === 0) fighter.vy = 11
}

function attack(heavy) {
  if (!started.value || lost.value || won.value || player.attacking > 0) return
  player.attacking = heavy ? 24 : 15
  const reach = heavy ? 82 : 66
  if (Math.abs(enemy.x - player.x) < reach) {
    const damage = heavy ? 12 : 7
    enemyHealth.value = Math.max(0, enemyHealth.value - damage)
    enemy.hurt = heavy ? 16 : 8
    enemy.vx = player.facing * (heavy ? 5 : 3)
    combo.value += 1
    addHitParticles(enemy.x, fighterGroundY(enemy) - 55)
    roundText.value = heavy ? '重击命中！' : '命中！'
    clearTimeout(comboTimeout)
    comboTimeout = setTimeout(() => { combo.value = 0 }, 1200)
  }
}

function addHitParticles(x, y) {
  for (let i = 0; i < 7; i += 1) {
    particles.push({
      x,
      y,
      vx: (Math.random() - 0.5) * 8,
      vy: (Math.random() - 0.7) * 7,
      life: 24
    })
  }
}

function fighterGroundY(fighter) {
  return canvas ? canvas.getBoundingClientRect().height - 54 - fighter.y : 300
}

function update(delta) {
  if (!started.value || won.value || lost.value) return

  const speed = 5.2
  player.vx = 0
  if (keys.has('a') || keys.has('arrowleft')) player.vx = -speed
  if (keys.has('d') || keys.has('arrowright')) player.vx = speed
  if (player.vx !== 0) player.facing = player.vx > 0 ? 1 : -1

  if (enemy.attacking <= 0 && started.value) {
    const distance = enemy.x - player.x
    if (Math.abs(distance) > 72) {
      enemy.vx = distance > 0 ? -2.5 : 2.5
      enemy.facing = distance > 0 ? -1 : 1
    } else {
      enemy.attacking = 18
      if (Math.random() > 0.45) {
        playerHealth.value = Math.max(0, playerHealth.value - 7)
        player.hurt = 12
        player.vx = enemy.facing * 4
        addHitParticles(player.x, fighterGroundY(player) - 55)
        roundText.value = '对手反击！'
      }
    }
  }

  for (const fighter of [player, enemy]) {
    fighter.x += fighter.vx
    fighter.vy -= 0.55 * delta
    fighter.y += fighter.vy
    if (fighter.y <= 0) {
      fighter.y = 0
      fighter.vy = 0
    }
    fighter.x = Math.max(35, Math.min(765, fighter.x))
    fighter.attacking = Math.max(0, fighter.attacking - delta)
    fighter.hurt = Math.max(0, fighter.hurt - delta)
  }

  for (const particle of particles) {
    particle.x += particle.vx
    particle.y += particle.vy
    particle.vy += 0.28
    particle.life -= delta
  }
  for (let i = particles.length - 1; i >= 0; i -= 1) {
    if (particles[i].life <= 0) particles.splice(i, 1)
  }

  if (enemyHealth.value <= 0) {
    won.value = true
    started.value = false
    roundText.value = '胜利！对手已被击倒。'
  }
  if (playerHealth.value <= 0) {
    lost.value = true
    started.value = false
    roundText.value = '失败！再战一局。'
  }
}

function drawStickFighter(fighter, isPlayer) {
  const rect = canvas.getBoundingClientRect()
  const ground = rect.height - 54 - fighter.y
  const x = fighter.x
  const facing = fighter.facing
  const color = isPlayer ? '#e8d08a' : '#cf6e64'
  const stroke = fighter.hurt > 0 ? '#ffffff' : color

  context.save()
  context.translate(x, ground)
  context.scale(facing, 1)
  context.strokeStyle = stroke
  context.fillStyle = stroke
  context.lineWidth = 7
  context.lineCap = 'round'
  context.lineJoin = 'round'

  context.beginPath()
  context.arc(0, -88, 18, 0, Math.PI * 2)
  context.fill()

  context.beginPath()
  context.moveTo(0, -70)
  context.lineTo(0, -28)
  context.stroke()

  const attackStep = fighter.attacking > 0 ? 28 : 0
  context.beginPath()
  context.moveTo(0, -57)
  context.lineTo(-28 - attackStep * 0.25, -38)
  context.moveTo(0, -57)
  context.lineTo(28 + attackStep, -42)
  context.stroke()

  context.beginPath()
  context.moveTo(0, -28)
  context.lineTo(-24, 0)
  context.moveTo(0, -28)
  context.lineTo(24, 0)
  context.stroke()

  context.restore()
}

function draw() {
  const rect = canvas.getBoundingClientRect()
  context.clearRect(0, 0, rect.width, rect.height)

  context.fillStyle = '#18202a'
  context.fillRect(0, 0, rect.width, rect.height)
  context.fillStyle = '#202b36'
  context.fillRect(0, rect.height - 54, rect.width, 54)

  context.strokeStyle = 'rgba(232, 208, 138, 0.12)'
  context.lineWidth = 1
  for (let x = 0; x < rect.width; x += 40) {
    context.beginPath()
    context.moveTo(x, 0)
    context.lineTo(x, rect.height - 54)
    context.stroke()
  }

  drawStickFighter(player, true)
  drawStickFighter(enemy, false)

  context.fillStyle = '#d5b866'
  for (const particle of particles) {
    context.fillRect(particle.x, particle.y, 4, 4)
  }
}

function loop(time) {
  const delta = Math.min((time - lastTime) / 16.67, 2) || 1
  lastTime = time
  update(delta)
  draw()
  animationId = requestAnimationFrame(loop)
}

onMounted(() => {
  canvas = canvasRef.value
  context = canvas.getContext('2d')
  resizeCanvas()
  window.addEventListener('resize', resizeCanvas)
  window.addEventListener('keydown', keyDown)
  window.addEventListener('keyup', keyUp)
  animationId = requestAnimationFrame(loop)
})

onBeforeUnmount(() => {
  window.removeEventListener('resize', resizeCanvas)
  window.removeEventListener('keydown', keyDown)
  window.removeEventListener('keyup', keyUp)
  cancelAnimationFrame(animationId)
  clearTimeout(comboTimeout)
})
</script>

<template>
  <div class="fight-page">
    <header class="fight-header">
      <div>
        <p>地下擂台</p>
        <h1>火柴人格斗</h1>
      </div>
      <button class="start-button" :disabled="started && !won && !lost" @click="resetRound">
        {{ won || lost ? '再来一局' : started ? '对战中' : '开始对战' }}
      </button>
    </header>

    <main class="fight-layout">
      <section class="arena-panel">
        <div class="health-row">
          <div class="health-side">
            <div class="health-name">白影 <span>{{ Math.ceil(playerHealth) }}</span></div>
            <div class="health-track"><i :style="{ width: `${playerHealth}%` }"></i></div>
          </div>
          <div class="round-score">{{ healthLabel }}</div>
          <div class="health-side enemy-side">
            <div class="health-name"><span>{{ Math.ceil(enemyHealth) }}</span> 赤影</div>
            <div class="health-track"><i :style="{ width: `${enemyHealth}%` }"></i></div>
          </div>
        </div>

        <canvas ref="canvasRef" class="fight-canvas"></canvas>

        <div class="round-log">
          <span :class="{ live: started }"></span>
          {{ roundText }}
        </div>
      </section>

      <aside class="control-panel">
        <div class="combo-box">
          <span>连击</span>
          <strong>x{{ combo }}</strong>
        </div>
        <div class="control-title">操作</div>
        <div class="control-row"><b>A / D</b><span>左右移动</span></div>
        <div class="control-row"><b>W</b><span>跳跃</span></div>
        <div class="control-row"><b>J</b><span>普通攻击</span></div>
        <div class="control-row"><b>K</b><span>重击</span></div>

        <div class="mobile-controls">
          <button @pointerdown="keyDown({ key: 'a' })" @pointerup="keyUp({ key: 'a' })">←</button>
          <button @pointerdown="keyDown({ key: 'd' })" @pointerup="keyUp({ key: 'd' })">→</button>
          <button @pointerdown="jump(player)">跳</button>
          <button @pointerdown="attack(false)">攻</button>
          <button @pointerdown="attack(true)">重</button>
        </div>
      </aside>
    </main>
  </div>
</template>

<style scoped>
.fight-page {
  min-height: calc(100vh - 124px);
  padding: 20px;
  background: linear-gradient(135deg, #171b21 0%, #242a32 58%, #11151a 100%);
  color: #ebe8dc;
  border-radius: 8px;
}

.fight-header {
  max-width: 1040px;
  margin: 0 auto 14px;
  display: flex;
  align-items: end;
  justify-content: space-between;
}

.fight-header p { margin: 0 0 3px; color: #929ba7; font-size: 12px; }
.fight-header h1 { margin: 0; font-family: Impact, 'Microsoft YaHei', sans-serif; font-size: 34px; letter-spacing: 3px; }

.start-button {
  height: 38px;
  border: 1px solid #d6b866;
  border-radius: 4px;
  background: #d6b866;
  color: #1b1e22;
  font-weight: 700;
  cursor: pointer;
}
.start-button:disabled { cursor: default; opacity: 0.55; }

.fight-layout {
  max-width: 1040px;
  margin: 0 auto;
  display: grid;
  grid-template-columns: minmax(480px, 800px) 220px;
  gap: 14px;
}

.arena-panel,
.control-panel {
  border: 1px solid rgba(216, 184, 102, 0.16);
  background: rgba(11, 14, 18, 0.72);
}

.arena-panel { padding: 12px; border-radius: 6px; }
.control-panel { border-radius: 6px; padding: 14px; }

.health-row {
  height: 58px;
  display: grid;
  grid-template-columns: 1fr 56px 1fr;
  align-items: center;
  gap: 10px;
}

.health-name { display: flex; justify-content: space-between; margin-bottom: 6px; font-size: 13px; color: #d8d4c8; }
.enemy-side .health-name { text-align: right; }
.health-track { height: 9px; overflow: hidden; background: #343943; border: 1px solid #4b515b; }
.health-track i { display: block; height: 100%; background: #d8b95f; transition: width 0.18s; }
.enemy-side .health-track i { margin-left: auto; background: #c96b62; }
.round-score { text-align: center; color: #9da5af; font-size: 12px; }

.fight-canvas {
  display: block;
  width: 100%;
  height: 420px;
  border: 1px solid rgba(216, 184, 102, 0.12);
  background: #18202a;
}

.round-log {
  min-height: 42px;
  display: flex;
  align-items: center;
  gap: 8px;
  color: #adb5bf;
  font-size: 13px;
}
.round-log span { width: 7px; height: 7px; border-radius: 50%; background: #69707a; }
.round-log span.live { background: #d8b95f; box-shadow: 0 0 9px #d8b95f; }

.combo-box {
  height: 82px;
  display: flex;
  align-items: center;
  justify-content: space-between;
  border-bottom: 1px solid rgba(216, 184, 102, 0.12);
  color: #969fa9;
}
.combo-box strong { color: #d8b95f; font-size: 32px; }
.control-title { height: 42px; display: flex; align-items: center; color: #969fa9; font-size: 13px; }
.control-row { min-height: 46px; display: grid; grid-template-columns: 58px 1fr; align-items: center; border-top: 1px solid rgba(216, 184, 102, 0.08); }
.control-row b { color: #e1c778; }
.control-row span { color: #adb5bf; font-size: 13px; }

.mobile-controls {
  display: grid;
  grid-template-columns: repeat(5, 1fr);
  gap: 6px;
  margin-top: 14px;
}
.mobile-controls button {
  height: 38px;
  border: 1px solid #4a515b;
  border-radius: 4px;
  background: #272d35;
  color: #e8e8e2;
  touch-action: none;
}

@media (max-width: 900px) {
  .fight-layout { grid-template-columns: 1fr; }
  .fight-canvas { height: 360px; }
  .control-panel { display: grid; grid-template-columns: 120px 1fr; }
  .control-title, .control-row { grid-column: 2; }
  .combo-box { grid-row: 1 / span 5; grid-column: 1; border-right: 1px solid rgba(216, 184, 102, 0.12); border-bottom: 0; padding-right: 12px; }
  .mobile-controls { grid-column: 1 / -1; }
}

@media (max-width: 560px) {
  .fight-page { padding: 10px; }
  .fight-header h1 { font-size: 25px; }
  .fight-layout { grid-template-columns: 1fr; }
  .fight-canvas { height: 320px; }
  .control-panel { display: block; }
  .combo-box { height: 58px; border-right: 0; }
}
</style>

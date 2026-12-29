<script setup>
import { computed, onBeforeUnmount, onMounted, ref } from 'vue'

const canvasRef = ref(null)
const started = ref(false)
const won = ref(false)
const lost = ref(false)
const combo = ref(0)
const roundText = ref('J 连段 · K 重击 · L 冲刺 · U 格挡 · I 破军斩')

const playerHealth = ref(100)
const enemyHealth = ref(100)
const energy = ref(100)
const skillOneCooldown = ref(0)
const skillTwoCooldown = ref(0)
const blockActive = ref(false)
const weaponName = ref('疾风短剑')

let canvas = null
let context = null
let animationId = 0
let lastTime = 0
let comboTimeout = 0
let enemyThinkTimer = 0

const player = { x: 170, y: 0, vx: 0, vy: 0, facing: 1, attacking: 0, attackType: '', hurt: 0, blocking: false, dash: 0, comboStep: 0 }
const enemy = { x: 630, y: 0, vx: 0, vy: 0, facing: -1, attacking: 0, attackType: '', hurt: 0, blocking: false, dash: 0 }
const keys = new Set()
const particles = []
const effects = []
const trails = []
const shockwaves = []
let sceneTime = 0

const healthLabel = computed(() => `${Math.ceil(playerHealth.value)} : ${Math.ceil(enemyHealth.value)}`)
const skillOneReady = computed(() => skillOneCooldown.value <= 0)
const skillTwoReady = computed(() => skillTwoCooldown.value <= 0 && energy.value >= 60)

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
  energy.value = 100
  skillOneCooldown.value = 0
  skillTwoCooldown.value = 0
  blockActive.value = false
  player.x = 170
  enemy.x = 630
  player.y = enemy.y = 0
  player.vx = enemy.vx = player.vy = enemy.vy = 0
  player.attacking = enemy.attacking = player.hurt = enemy.hurt = 0
  player.attacking = 0
  player.attackType = enemy.attackType = ''
  player.blocking = enemy.blocking = false
  player.comboStep = 0
  particles.length = 0
  effects.length = 0
  trails.length = 0
  shockwaves.length = 0
  weaponName.value = '疾风短剑'
  roundText.value = '决斗开始！'
}

function keyDown(event) {
  const key = event.key.toLowerCase()
  if (['a', 'd', 'w', 'j', 'k', 'l', 'u', 'i', 'o', 'arrowleft', 'arrowright', 'arrowup'].includes(key)) {
    event.preventDefault?.()
  }
  keys.add(key)
  if (key === 'w' || key === 'arrowup') jump(player)
  if (key === 'j') lightAttack()
  if (key === 'k') heavyAttack()
  if (key === 'l') dash(player)
  if (key === 'u') player.blocking = true
  if (key === 'i') ultimateSkill()
  if (key === 'o') riftSkill()
}

function keyUp(event) {
  const key = event.key.toLowerCase()
  keys.delete(key)
  if (key === 'u') player.blocking = false
}

function jump(fighter) {
  if (started.value && !lost.value && !won.value && fighter.y === 0) fighter.vy = 13
}

function lightAttack() {
  if (!started.value || player.attacking > 0 || player.hurt > 0) return
  player.comboStep = player.comboStep >= 3 ? 1 : player.comboStep + 1
  player.attacking = player.comboStep === 3 ? 18 : 12
  player.attackType = `light${player.comboStep}`
  weaponName.value = player.comboStep === 3 ? '焰纹长剑' : '疾风短剑'
  const reach = player.comboStep === 3 ? 88 : 62
  hitEnemy(player, reach, 5 + player.comboStep * 2, 3)
}

function heavyAttack() {
  if (!started.value || player.attacking > 0 || player.hurt > 0) return
  player.attacking = 30
  player.attackType = 'heavy'
  weaponName.value = '玄铁重刃'
  hitEnemy(player, 92, 14, 6)
  skillOneCooldown.value = Math.max(skillOneCooldown.value, 8)
}

function dash(fighter) {
  if (!started.value || fighter.dash > 0 || fighter.y !== 0) return
  fighter.dash = 12
  fighter.vx = fighter.facing * 13
  if (fighter === player) roundText.value = '闪身冲刺！'
}

function riftSkill() {
  if (!started.value || !skillOneReady.value || player.attacking > 0) return
  player.attacking = 36
  player.attackType = 'rift'
  skillOneCooldown.value = 8
  hitEnemy(player, 118, 18, 7)
  weaponName.value = '裂空拳刃'
  shockwaves.push({ x: player.x + player.facing * 45, y: fighterGroundY(player) - 68, vx: player.facing * 11, life: 32, maxLife: 32, type: 'rift' })
  effects.push({ type: 'slash', x: player.x + player.facing * 60, y: fighterGroundY(player) - 65, facing: player.facing, life: 34, maxLife: 34 })
  roundText.value = '裂空掌！横扫近身！'
  addSkillParticles(enemy.x, fighterGroundY(enemy) - 55)
}

function ultimateSkill() {
  if (!started.value || !skillTwoReady.value) return
  player.attacking = 42
  player.attackType = 'ultimate'
  energy.value -= 60
  skillTwoCooldown.value = 12
  hitEnemy(player, 150, 24, 9)
  roundText.value = '破军斩！'
  weaponName.value = '破军神刃'
  shockwaves.push({ x: player.x + player.facing * 50, y: fighterGroundY(player) - 72, vx: player.facing * 15, life: 42, maxLife: 42, type: 'ultimate' })
  effects.push({ type: 'ultimate', x: enemy.x, y: fighterGroundY(enemy) - 70, facing: player.facing, life: 48, maxLife: 48 })
  addSkillParticles(enemy.x, fighterGroundY(enemy) - 65)
}

function hitEnemy(attacker, reach, damage, knockback) {
  if (Math.abs(enemy.x - attacker.x) >= reach) return
  if (enemy.blocking && attacker.facing === enemy.facing * -1) {
    enemyHealth.value = Math.max(0, enemyHealth.value - 2)
    energy.value = Math.min(100, energy.value + 8)
    roundText.value = '格挡！只造成少量伤害'
  } else {
    enemyHealth.value = Math.max(0, enemyHealth.value - damage)
    enemy.hurt = attacker.attackType === 'ultimate' ? 24 : 12
    enemy.vx = attacker.facing * knockback
    combo.value += 1
    energy.value = Math.min(100, energy.value + damage * 1.8)
    roundText.value = attacker.attackType === 'ultimate' ? '破军斩命中！' : `${attacker.attackType} 命中！连击 x${combo.value}`
  }
  addHitParticles(enemy.x, fighterGroundY(enemy) - 55)
  clearTimeout(comboTimeout)
  comboTimeout = setTimeout(() => { combo.value = 0 }, 1400)
}

function enemyStrike() {
  if (!started.value || enemy.attacking > 0) return
  const distance = enemy.x - player.x
  enemy.facing = distance > 0 ? -1 : 1
  enemy.attacking = 20
  enemy.attackType = Math.random() > 0.72 ? 'heavy' : 'light'
  const reach = enemy.attackType === 'heavy' ? 82 : 64
  if (Math.abs(distance) < reach) {
    if (player.blocking) {
      playerHealth.value = Math.max(0, playerHealth.value - 2)
      energy.value = Math.min(100, energy.value + 10)
      roundText.value = '完美格挡，获得能量！'
      addHitParticles(player.x, fighterGroundY(player) - 55)
    } else {
      const damage = enemy.attackType === 'heavy' ? 12 : 7
      playerHealth.value = Math.max(0, playerHealth.value - damage)
      player.hurt = 14
      player.vx = enemy.facing * 5
      roundText.value = enemy.attackType === 'heavy' ? '赤影重击命中！' : '赤影攻击命中！'
      addHitParticles(player.x, fighterGroundY(player) - 55)
    }
  }
}

function addHitParticles(x, y) {
  for (let i = 0; i < 9; i += 1) {
    particles.push({ x, y, vx: (Math.random() - 0.5) * 9, vy: (Math.random() - 0.8) * 8, life: 28 })
  }
}

function addSkillParticles(x, y) {
  for (let i = 0; i < 22; i += 1) {
    particles.push({ x, y, vx: (Math.random() - 0.5) * 18, vy: (Math.random() - 0.8) * 14, life: 38 })
  }
}

function fighterGroundY(fighter) {
  return canvas ? canvas.getBoundingClientRect().height - 54 - fighter.y : 300
}

function update(delta) {
  if (!started.value || won.value || lost.value) return

  const speed = player.blocking ? 2.2 : 5.2
  player.vx *= player.dash > 0 ? 0.92 : 0.72
  if (!player.dash) {
    if (keys.has('a') || keys.has('arrowleft')) player.vx = -speed
    if (keys.has('d') || keys.has('arrowright')) player.vx = speed
  }
  if (Math.abs(player.vx) > 0.1) player.facing = player.vx > 0 ? 1 : -1
  player.blocking = keys.has('u')
  blockActive.value = player.blocking

  enemyThinkTimer -= delta
  const distance = enemy.x - player.x
  if (enemyThinkTimer <= 0) {
    enemyThinkTimer = 32 + Math.random() * 38
    if (Math.abs(distance) > 78) {
      enemy.vx = distance > 0 ? -3.2 : 3.2
      enemy.facing = distance > 0 ? -1 : 1
      if (Math.random() > 0.82) dash(enemy)
    } else {
      enemy.blocking = Math.random() > 0.72
      setTimeout(() => { enemy.blocking = false }, 450)
      enemyStrike()
    }
  } else {
    enemy.vx *= 0.82
  }

  for (const fighter of [player, enemy]) {
    fighter.x += fighter.vx
    fighter.vy -= 0.55 * delta
    fighter.y += fighter.vy
    if (fighter.y <= 0) { fighter.y = 0; fighter.vy = 0 }
    fighter.x = Math.max(35, Math.min(765, fighter.x))
    fighter.attacking = Math.max(0, fighter.attacking - delta)
    fighter.hurt = Math.max(0, fighter.hurt - delta)
    fighter.dash = Math.max(0, (fighter.dash || 0) - delta)
  }

  skillOneCooldown.value = Math.max(0, skillOneCooldown.value - delta / 60)
  skillTwoCooldown.value = Math.max(0, skillTwoCooldown.value - delta / 60)

  sceneTime += delta

  if (player.dash > 0 || Math.abs(player.vx) > 8) {
    trails.push({ x: player.x, y: player.y, life: 12, color: '#e8d08a' })
  }
  if (enemy.dash > 0 || Math.abs(enemy.vx) > 8) {
    trails.push({ x: enemy.x, y: enemy.y, life: 12, color: '#cf6e64' })
  }

  for (const particle of particles) {
    particle.x += particle.vx
    particle.y += particle.vy
    particle.vy += 0.28
    particle.life -= delta
  }
  for (const trail of trails) trail.life -= delta
  for (const effect of effects) effect.life -= delta
  for (const wave of shockwaves) {
    wave.x += wave.vx * delta
    wave.life -= delta
  }
  for (let i = particles.length - 1; i >= 0; i -= 1) {
    if (particles[i].life <= 0) particles.splice(i, 1)
  }
  for (let i = trails.length - 1; i >= 0; i -= 1) {
    if (trails[i].life <= 0) trails.splice(i, 1)
  }
  for (let i = effects.length - 1; i >= 0; i -= 1) {
    if (effects[i].life <= 0) effects.splice(i, 1)
  }
  for (let i = shockwaves.length - 1; i >= 0; i -= 1) {
    if (shockwaves[i].life <= 0) shockwaves.splice(i, 1)
  }

  if (enemyHealth.value <= 0) {
    won.value = true
    started.value = false
    roundText.value = '胜利！赤影已被击倒。'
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
  if (fighter.blocking) {
    context.strokeStyle = '#69a7b8'
    context.lineWidth = 4
    context.beginPath()
    context.arc(8, -55, 48, -1.3, 1.3)
    context.stroke()
  }

  if (fighter.attackType === 'ultimate' && fighter.attacking > 0) {
    context.strokeStyle = '#f3d88a'
    context.lineWidth = 10
    context.beginPath()
    context.arc(25 * facing, -58, 55, -1.3, 1.25)
    context.stroke()
  }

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

  if (isPlayer) {
    context.save()
    context.translate(24 + attackStep * 0.6, -55)
    context.rotate(fighter.attacking > 0 ? -0.75 : -0.25)
    context.strokeStyle = weaponName.value === '玄铁重刃' ? '#8fc0c9' : '#f1d58b'
    context.fillStyle = context.strokeStyle
    context.lineWidth = weaponName.value === '玄铁重刃' ? 8 : 5
    context.beginPath()
    context.moveTo(0, 0)
    context.lineTo(58 + (weaponName.value === '玄铁重刃' ? 12 : 0), 0)
    context.stroke()
    if (weaponName.value !== '疾风短剑') {
      context.beginPath()
      context.moveTo(58, -7)
      context.lineTo(70, 0)
      context.lineTo(58, 7)
      context.closePath()
      context.fill()
    }
    context.restore()
  } else {
    context.save()
    context.translate(24, -55)
    context.rotate(fighter.attacking > 0 ? -0.8 : -0.2)
    context.strokeStyle = '#c96b62'
    context.lineWidth = 6
    context.beginPath()
    context.moveTo(0, 0)
    context.lineTo(54, 0)
    context.stroke()
    context.restore()
  }

  context.restore()
}

function draw() {
  const rect = canvas.getBoundingClientRect()
  context.clearRect(0, 0, rect.width, rect.height)

  const sky = context.createLinearGradient(0, 0, 0, rect.height)
  sky.addColorStop(0, '#111925')
  sky.addColorStop(0.65, '#263342')
  sky.addColorStop(1, '#171c22')
  context.fillStyle = sky
  context.fillRect(0, 0, rect.width, rect.height)

  context.fillStyle = 'rgba(232, 208, 138, 0.10)'
  for (let i = 0; i < 18; i += 1) {
    const x = (i * 83 + sceneTime * 0.12) % (rect.width + 40) - 20
    const y = 35 + (i % 5) * 26
    context.beginPath()
    context.arc(x, y, i % 3 === 0 ? 1.8 : 1, 0, Math.PI * 2)
    context.fill()
  }

  context.fillStyle = '#202733'
  for (let i = 0; i < 7; i += 1) {
    const x = i * 135 - 30
    const height = 80 + (i % 3) * 28
    context.fillRect(x, rect.height - 54 - height, 118, height)
    context.fillStyle = i % 2 === 0 ? 'rgba(213, 184, 102, 0.13)' : 'rgba(111, 164, 170, 0.10)'
    for (let row = 0; row < 3; row += 1) {
      for (let col = 0; col < 3; col += 1) {
        context.fillRect(x + 18 + col * 28, rect.height - 54 - height + 18 + row * 26, 8, 10)
      }
    }
    context.fillStyle = '#202733'
  }

  context.fillStyle = '#202b36'
  context.fillRect(0, rect.height - 54, rect.width, 54)
  context.strokeStyle = 'rgba(232, 208, 138, 0.12)'
  context.lineWidth = 1
  for (let x = 0; x < rect.width; x += 40) {
    context.beginPath()
    context.moveTo(x, rect.height - 54)
    context.lineTo(x - 18, rect.height)
    context.stroke()
  }
  context.beginPath()
  context.moveTo(48, rect.height - 15)
  context.lineTo(120, rect.height - 11)
  context.lineTo(92, rect.height - 5)
  context.stroke()
  context.beginPath()
  context.moveTo(rect.width - 140, rect.height - 18)
  context.lineTo(rect.width - 72, rect.height - 8)
  context.stroke()

  for (const lanternX of [55, rect.width - 55]) {
    const glow = context.createRadialGradient(lanternX, 72, 2, lanternX, 72, 42)
    glow.addColorStop(0, 'rgba(213, 184, 102, 0.28)')
    glow.addColorStop(1, 'rgba(213, 184, 102, 0)')
    context.fillStyle = glow
    context.fillRect(lanternX - 42, 30, 84, 84)
    context.fillStyle = '#b99a54'
    context.fillRect(lanternX - 9, 58, 18, 24)
  }

  for (const trail of trails) {
    const alpha = Math.max(0, trail.life / 12)
    context.globalAlpha = alpha * 0.28
    context.strokeStyle = trail.color
    context.lineWidth = 7
    context.beginPath()
    context.arc(trail.x, rect.height - 54 - trail.y - 88, 18, 0, Math.PI * 2)
    context.stroke()
  }
  context.globalAlpha = 1

  drawStickFighter(player, true)
  drawStickFighter(enemy, false)

  for (const effect of effects) {
    const progress = 1 - effect.life / effect.maxLife
    context.save()
    context.translate(effect.x, effect.y)
    context.scale(effect.facing, 1)
    context.globalAlpha = Math.max(0, 1 - progress)
    context.lineWidth = 8 - progress * 5
    if (effect.type === 'ultimate') {
      context.strokeStyle = '#f3d88a'
      context.beginPath()
      context.arc(0, 0, 28 + progress * 90, -1.2, 1.2)
      context.stroke()
    } else {
      context.strokeStyle = '#69a7b8'
      context.beginPath()
      context.arc(-20, 0, 35 + progress * 70, -1.1, 1.1)
      context.stroke()
    }
    context.restore()
  }

  for (const particle of particles) {
    context.fillStyle = particle.life > 18 ? '#f3d88a' : '#69a7b8'
    context.fillRect(particle.x, particle.y, 4, 4)
  }

  if (won.value || lost.value) {
    context.fillStyle = 'rgba(8, 11, 15, 0.72)'
    context.fillRect(0, 0, rect.width, rect.height)
    context.textAlign = 'center'
    context.fillStyle = won.value ? '#e8d08a' : '#cf6e64'
    context.font = 'bold 54px Impact, Microsoft YaHei'
    context.fillText(won.value ? '胜 利' : '败 北', rect.width / 2, rect.height * 0.48)
    context.fillStyle = '#d8d4c8'
    context.font = '16px Microsoft YaHei'
    context.fillText(won.value ? '赤影已被击倒' : '再战一局，重整旗鼓', rect.width / 2, rect.height * 0.48 + 38)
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
        <p>地下擂台 · 第七战场</p>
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
          <div class="round-score">
        <span>VS</span>
        <strong>{{ healthLabel }}</strong>
      </div>
          <div class="health-side enemy-side">
            <div class="health-name"><span>{{ Math.ceil(enemyHealth) }}</span> 赤影</div>
            <div class="health-track"><i :style="{ width: `${enemyHealth}%` }"></i></div>
          </div>
        </div>

        <div class="energy-row">
          <span>内力</span>
          <div class="energy-track"><i :style="{ width: `${energy}%` }"></i></div>
          <strong>{{ Math.ceil(energy) }}</strong>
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
        <div class="weapon-box">
          <span>当前武器</span>
          <strong>{{ weaponName }}</strong>
        </div>
        <div class="control-title">基础操作</div>
        <div class="control-row"><b>A / D</b><span>左右移动</span></div>
        <div class="control-row"><b>W</b><span>跳跃</span></div>
        <div class="control-row"><b>J</b><span>三段连击</span></div>
        <div class="control-row"><b>K</b><span>重击</span></div>
        <div class="control-row"><b>L</b><span>闪身冲刺</span></div>
        <div class="control-row"><b>U</b><span>格挡减伤</span></div>

        <div class="control-title skill-title">技能</div>
        <div class="skill-preview">
          <div class="skill-icon rift">裂</div>
          <div class="skill-icon ultimate">破</div>
          <div class="skill-icon guard">挡</div>
        </div>
        <div class="skill-row" :class="{ ready: skillOneReady }">
          <b>O 裂空掌</b>
          <span>{{ skillOneReady ? '可释放' : `${Math.ceil(skillOneCooldown)}s` }}</span>
        </div>
        <div class="skill-row ultimate" :class="{ ready: skillTwoReady }">
          <b>I 破军斩</b>
          <span>{{ skillTwoReady ? '内力 60' : `${Math.ceil(skillTwoCooldown)}s` }}</span>
        </div>

        <div class="mobile-controls">
          <button @pointerdown="keyDown({ key: 'a' })" @pointerup="keyUp({ key: 'a' })">←</button>
          <button @pointerdown="keyDown({ key: 'd' })" @pointerup="keyUp({ key: 'd' })">→</button>
          <button @pointerdown="jump(player)">跳</button>
          <button @pointerdown="lightAttack">攻</button>
          <button @pointerdown="heavyAttack">重</button>
          <button @pointerdown="dash(player)">冲</button>
          <button @pointerdown="keyDown({ key: 'u' })" @pointerup="keyUp({ key: 'u' })">挡</button>
          <button @pointerdown="riftSkill">裂</button>
          <button @pointerdown="ultimateSkill">破</button>
        </div>
      </aside>
    </main>
  </div>
</template>

<style scoped>
.fight-page {
  min-height: calc(100vh - 124px);
  padding: 20px;
  background:
    radial-gradient(circle at 18% 18%, rgba(216, 184, 102, 0.08), transparent 22%),
    linear-gradient(135deg, #171b21 0%, #242a32 58%, #11151a 100%);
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
.round-score { display: flex; flex-direction: column; align-items: center; color: #9da5af; font-size: 10px; }
.round-score span { color: #d8b95f; font-size: 12px; }
.round-score strong { margin-top: 3px; font-size: 12px; }

.fight-canvas {
  display: block;
  width: 100%;
  height: 420px;
  border: 1px solid rgba(216, 184, 102, 0.12);
  background: #18202a;
}

.energy-row {
  height: 38px;
  display: grid;
  grid-template-columns: 38px 1fr 34px;
  align-items: center;
  gap: 8px;
  color: #969fa9;
  font-size: 12px;
}
.energy-track { height: 7px; background: #343943; border: 1px solid #4b515b; }
.energy-track i { display: block; height: 100%; background: #69a7b8; transition: width 0.15s; }
.energy-row strong { text-align: right; color: #82bac8; }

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
.weapon-box {
  min-height: 58px;
  display: flex;
  flex-direction: column;
  justify-content: center;
  gap: 5px;
  border-bottom: 1px solid rgba(216, 184, 102, 0.12);
  color: #969fa9;
  font-size: 12px;
}
.weapon-box strong { color: #e1c778; font-size: 14px; }
.control-title { height: 42px; display: flex; align-items: center; color: #969fa9; font-size: 13px; }
.control-row { min-height: 46px; display: grid; grid-template-columns: 58px 1fr; align-items: center; border-top: 1px solid rgba(216, 184, 102, 0.08); }
.control-row b { color: #e1c778; }
.control-row span { color: #adb5bf; font-size: 13px; }
.skill-title { border-top: 1px solid rgba(216, 184, 102, 0.08); }
.skill-preview {
  display: grid;
  grid-template-columns: repeat(3, 1fr);
  gap: 8px;
  margin-bottom: 8px;
}
.skill-icon {
  aspect-ratio: 1;
  display: grid;
  place-items: center;
  border: 1px solid rgba(216, 184, 102, 0.14);
  border-radius: 50%;
  color: #d8d4c8;
  background: radial-gradient(circle, rgba(216, 184, 102, 0.14), rgba(18, 24, 30, 0.8) 68%);
  font-family: Georgia, 'Times New Roman', 'Songti SC', serif;
  font-size: 18px;
}
.skill-icon.ultimate { color: #f1d58b; border-color: rgba(241, 213, 139, 0.38); }
.skill-icon.guard { color: #82bac8; border-color: rgba(130, 186, 200, 0.38); }
.skill-row {
  min-height: 42px;
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 8px;
  border-top: 1px solid rgba(216, 184, 102, 0.08);
  color: #7f8791;
  font-size: 12px;
}
.skill-row b { color: #9da5af; }
.skill-row.ready b,
.skill-row.ready span { color: #82bac8; }
.skill-row.ultimate.ready b,
.skill-row.ultimate.ready span { color: #e1c778; }

.mobile-controls {
  display: grid;
  grid-template-columns: repeat(4, 1fr);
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

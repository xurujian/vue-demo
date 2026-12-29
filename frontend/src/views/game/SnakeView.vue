<script setup>
import { computed, onBeforeUnmount, onMounted, ref } from 'vue'

const canvasRef = ref(null)
const running = ref(false)
const paused = ref(false)
const gameOver = ref(false)
const score = ref(0)
const bestScore = ref(Number(localStorage.getItem('snake-best-score') || 0))
const level = ref(1)

let canvas = null
let context = null
let animationId = 0
let lastStepTime = 0

const gridSize = 20
const columns = 24
const rows = 24
let snake = []
let food = null
let direction = { x: 1, y: 0 }
let nextDirection = { x: 1, y: 0 }

const speedLabel = computed(() => ['稳健', '加速', '疾速', '极限'][Math.min(level.value - 1, 3)])

function resizeCanvas() {
  if (!canvas) return
  const rect = canvas.getBoundingClientRect()
  const ratio = Math.min(window.devicePixelRatio || 1, 2)
  canvas.width = Math.round(rect.width * ratio)
  canvas.height = Math.round(rect.height * ratio)
  context.setTransform(ratio, 0, 0, ratio, 0, 0)
}

function randomFood() {
  let point = null
  do {
    point = {
      x: Math.floor(Math.random() * columns),
      y: Math.floor(Math.random() * rows)
    }
  } while (snake.some((item) => item.x === point.x && item.y === point.y))
  food = point
}

function resetGame() {
  snake = [
    { x: 7, y: 12 },
    { x: 6, y: 12 },
    { x: 5, y: 12 },
    { x: 4, y: 12 }
  ]
  direction = { x: 1, y: 0 }
  nextDirection = { x: 1, y: 0 }
  score.value = 0
  level.value = 1
  paused.value = false
  gameOver.value = false
  running.value = true
  randomFood()
  lastStepTime = 0
}

function togglePause() {
  if (!running.value) return
  paused.value = !paused.value
}

function setDirection(x, y) {
  if (!running.value || paused.value) return
  if (direction.x === -x && direction.y === -y) return
  nextDirection = { x, y }
}

function step() {
  direction = nextDirection
  const head = snake[0]
  const next = { x: head.x + direction.x, y: head.y + direction.y }

  const hitWall = next.x < 0 || next.x >= columns || next.y < 0 || next.y >= rows
  const hitSelf = snake.some((item) => item.x === next.x && item.y === next.y)
  if (hitWall || hitSelf) {
    endGame()
    return
  }

  snake.unshift(next)
  if (food && next.x === food.x && next.y === food.y) {
    score.value += 10 * level.value
    level.value = Math.min(4, 1 + Math.floor(score.value / 100))
    if (score.value > bestScore.value) {
      bestScore.value = score.value
      localStorage.setItem('snake-best-score', String(bestScore.value))
    }
    randomFood()
  } else {
    snake.pop()
  }
}

function endGame() {
  running.value = false
  gameOver.value = true
  paused.value = false
  if (score.value > bestScore.value) {
    bestScore.value = score.value
    localStorage.setItem('snake-best-score', String(bestScore.value))
  }
}

function handleKey(event) {
  const key = event.key.toLowerCase()
  if (['arrowup', 'arrowdown', 'arrowleft', 'arrowright', 'w', 'a', 's', 'd', ' '].includes(key)) {
    event.preventDefault()
  }
  if (key === 'arrowup' || key === 'w') setDirection(0, -1)
  if (key === 'arrowdown' || key === 's') setDirection(0, 1)
  if (key === 'arrowleft' || key === 'a') setDirection(-1, 0)
  if (key === 'arrowright' || key === 'd') setDirection(1, 0)
  if (key === ' ') togglePause()
}

function drawBoard() {
  if (!canvas || !context) return
  const rect = canvas.getBoundingClientRect()
  context.clearRect(0, 0, rect.width, rect.height)

  context.fillStyle = '#101a18'
  context.fillRect(0, 0, rect.width, rect.height)

  context.strokeStyle = 'rgba(142, 188, 132, 0.08)'
  context.lineWidth = 1
  for (let x = 0; x <= columns; x += 1) {
    context.beginPath()
    context.moveTo(x * gridSize, 0)
    context.lineTo(x * gridSize, rows * gridSize)
    context.stroke()
  }
  for (let y = 0; y <= rows; y += 1) {
    context.beginPath()
    context.moveTo(0, y * gridSize)
    context.lineTo(columns * gridSize, y * gridSize)
    context.stroke()
  }

  if (food) {
    const x = food.x * gridSize
    const y = food.y * gridSize
    context.fillStyle = 'rgba(209, 92, 82, 0.18)'
    context.beginPath()
    context.arc(x + 10, y + 10, 9, 0, Math.PI * 2)
    context.fill()
    context.fillStyle = '#dc7165'
    context.beginPath()
    context.arc(x + 10, y + 10, 6, 0, Math.PI * 2)
    context.fill()
    context.fillStyle = '#aeca84'
    context.fillRect(x + 13, y + 1, 3, 6)
  }

  snake.forEach((item, index) => {
    const x = item.x * gridSize
    const y = item.y * gridSize
    context.fillStyle = index === 0 ? '#d7b86a' : '#86b668'
    context.fillRect(x + 2, y + 2, gridSize - 4, gridSize - 4)

    if (index === 0) {
      context.fillStyle = '#172019'
      const eyeA = direction.x !== 0
        ? { x: x + (direction.x > 0 ? 14 : 5), y: y + 6 }
        : { x: x + 6, y: y + (direction.y > 0 ? 14 : 5) }
      const eyeB = direction.x !== 0
        ? { x: x + (direction.x > 0 ? 14 : 5), y: y + 14 }
        : { x: x + 14, y: y + (direction.y > 0 ? 14 : 5) }
      context.fillRect(eyeA.x, eyeA.y, 3, 3)
      context.fillRect(eyeB.x, eyeB.y, 3, 3)
    }
  })

  if (paused.value) drawOverlay('暂停')
  if (gameOver.value) drawOverlay('游戏结束')
}

function drawOverlay(text) {
  const rect = canvas.getBoundingClientRect()
  context.fillStyle = 'rgba(8, 14, 12, 0.68)'
  context.fillRect(0, 0, rect.width, rect.height)
  context.fillStyle = '#e8d08a'
  context.textAlign = 'center'
  context.font = 'bold 34px Microsoft YaHei'
  context.fillText(text, rect.width / 2, rect.height / 2)
}

function loop(time) {
  const stepInterval = Math.max(55, 150 - (level.value - 1) * 25)
  if (running.value && !paused.value && time - lastStepTime >= stepInterval) {
    step()
    lastStepTime = time
  }
  drawBoard()
  animationId = requestAnimationFrame(loop)
}

onMounted(() => {
  canvas = canvasRef.value
  context = canvas.getContext('2d')
  resizeCanvas()
  window.addEventListener('resize', resizeCanvas)
  window.addEventListener('keydown', handleKey)
  resetGame()
  animationId = requestAnimationFrame(loop)
})

onBeforeUnmount(() => {
  window.removeEventListener('resize', resizeCanvas)
  window.removeEventListener('keydown', handleKey)
  cancelAnimationFrame(animationId)
})
</script>

<template>
  <div class="snake-page">
    <header class="snake-header">
      <div>
        <p>青苔庭院</p>
        <h1>贪吃蛇</h1>
      </div>
      <div class="header-actions">
        <button class="action-button" @click="togglePause" :disabled="gameOver || !running">
          {{ paused ? '继续' : '暂停' }}
        </button>
        <button class="action-button primary" @click="resetGame">重新开始</button>
      </div>
    </header>

    <main class="snake-layout">
      <section class="board-panel">
        <canvas ref="canvasRef" class="snake-canvas"></canvas>
      </section>

      <aside class="score-panel">
        <div class="score-item"><span>当前得分</span><strong>{{ score }}</strong></div>
        <div class="score-item"><span>最高得分</span><strong>{{ bestScore }}</strong></div>
        <div class="score-item"><span>速度等级</span><strong>{{ level }} · {{ speedLabel }}</strong></div>

        <div class="control-title">方向控制</div>
        <div class="key-grid">
          <span></span>
          <button @pointerdown="setDirection(0, -1)">↑</button>
          <span></span>
          <button @pointerdown="setDirection(-1, 0)">←</button>
          <button @pointerdown="setDirection(0, 1)">↓</button>
          <button @pointerdown="setDirection(1, 0)">→</button>
        </div>
        <div class="shortcut">WASD / 方向键移动，空格暂停</div>
      </aside>
    </main>
  </div>
</template>

<style scoped>
.snake-page {
  min-height: calc(100vh - 124px);
  padding: 20px;
  background: radial-gradient(circle at 20% 12%, rgba(153, 188, 132, 0.10), transparent 24%), linear-gradient(135deg, #17201d, #26322d 58%, #111816);
  color: #e8e6da;
  border-radius: 8px;
}

.snake-header {
  max-width: 860px;
  margin: 0 auto 14px;
  display: flex;
  align-items: end;
  justify-content: space-between;
}
.snake-header p { margin: 0 0 3px; color: #9dac99; font-size: 12px; letter-spacing: 2px; }
.snake-header h1 { margin: 0; font-family: Georgia, 'Times New Roman', 'Songti SC', serif; font-size: 32px; letter-spacing: 4px; }
.header-actions { display: flex; gap: 8px; }
.action-button { height: 38px; padding: 0 14px; border: 1px solid #69766d; border-radius: 4px; background: #26332e; color: #dfe7dc; cursor: pointer; }
.action-button.primary { border-color: #d0ad63; background: #d0ad63; color: #1b211d; font-weight: 700; }
.action-button:disabled { opacity: 0.45; cursor: default; }

.snake-layout {
  max-width: 860px;
  margin: 0 auto;
  display: grid;
  grid-template-columns: 480px 220px;
  gap: 14px;
}
.board-panel,
.score-panel {
  border: 1px solid rgba(207, 193, 150, 0.14);
  background: rgba(10, 18, 15, 0.72);
  border-radius: 6px;
}
.board-panel { padding: 12px; }
.snake-canvas { display: block; width: 480px; height: 480px; border: 1px solid rgba(142, 188, 132, 0.12); background: #101a18; }
.score-panel { padding: 14px; }
.score-item { min-height: 68px; display: flex; flex-direction: column; justify-content: center; gap: 5px; border-bottom: 1px solid rgba(207, 193, 150, 0.10); }
.score-item span { color: #98a69a; font-size: 12px; }
.score-item strong { color: #dbc37f; font-size: 20px; }
.control-title { height: 42px; display: flex; align-items: center; color: #98a69a; font-size: 13px; }
.key-grid { width: 150px; margin: 0 auto; display: grid; grid-template-columns: repeat(3, 46px); gap: 6px; }
.key-grid button { height: 46px; border: 1px solid #526158; border-radius: 4px; background: #26332e; color: #e8e6da; font-size: 18px; touch-action: none; }
.shortcut { margin-top: 14px; color: #8e9a91; font-size: 12px; line-height: 1.7; text-align: center; }

@media (max-width: 760px) {
  .snake-layout { grid-template-columns: 1fr; }
  .board-panel { width: 100%; }
  .snake-canvas { width: 100%; height: auto; aspect-ratio: 1; }
}

@media (max-width: 520px) {
  .snake-page { padding: 10px; }
  .snake-header h1 { font-size: 25px; }
  .snake-layout { grid-template-columns: 1fr; }
  .header-actions { flex-direction: column; }
}
</style>

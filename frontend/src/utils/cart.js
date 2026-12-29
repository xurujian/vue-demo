import { getUserName } from '@/utils/auth'

function cartKey() {
  const user = getUserName() || 'guest'
  return `xvexi_cart_${user}`
}

export function loadCart() {
  try {
    const value = JSON.parse(localStorage.getItem(cartKey()) || '[]')
    return Array.isArray(value) ? value : []
  } catch {
    return []
  }
}

export function saveCart(items) {
  localStorage.setItem(cartKey(), JSON.stringify(items || []))
  window.dispatchEvent(new CustomEvent('xvexi-cart-change'))
}

export function addToCart(goods, quantity = 1) {
  const cart = loadCart()
  const index = cart.findIndex((item) => item.goodsId === goods.id)
  const stock = Number(goods.stock) || 0
  if (index >= 0) {
    cart[index].quantity = Math.min(stock, cart[index].quantity + Number(quantity || 1))
  } else {
    cart.push({
      goodsId: goods.id,
      goodsName: goods.goodsName,
      price: Number(goods.price),
      stock,
      images: goods.images || '',
      quantity: Math.min(stock, Math.max(1, Number(quantity || 1)))
    })
  }
  saveCart(cart)
  return cart
}

export function clearCart() {
  saveCart([])
}

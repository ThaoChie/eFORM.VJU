import { Eraser, Check } from "lucide-react"
import { useEffect, useRef, useState } from "react"
import { Button } from "../ui/Primitives"

export default function SignatureCanvas({ onApply, disabled = false }) {
  const canvasRef = useRef(null)
  const [drawing, setDrawing] = useState(false)
  const [hasStroke, setHasStroke] = useState(false)

  useEffect(() => {
    const canvas = canvasRef.current
    if (!canvas) return
    const ctx = canvas.getContext("2d")
    ctx.lineCap = "round"
    ctx.lineJoin = "round"
    ctx.lineWidth = 3
    ctx.strokeStyle = "#111827"
  }, [])

  const getPos = (e) => {
    const canvas = canvasRef.current
    const rect = canvas.getBoundingClientRect()
    const clientX = e.touches ? e.touches[0].clientX : e.clientX
    const clientY = e.touches ? e.touches[0].clientY : e.clientY
    return {
      x: ((clientX - rect.left) / rect.width) * canvas.width,
      y: ((clientY - rect.top) / rect.height) * canvas.height,
    }
  }

  const startDraw = (e) => {
    if (disabled) return
    const canvas = canvasRef.current
    const ctx = canvas.getContext("2d")
    const pos = getPos(e)
    ctx.beginPath()
    ctx.moveTo(pos.x, pos.y)
    setDrawing(true)
    setHasStroke(true)
  }

  const draw = (e) => {
    if (!drawing || disabled) return
    const canvas = canvasRef.current
    const ctx = canvas.getContext("2d")
    const pos = getPos(e)
    ctx.lineTo(pos.x, pos.y)
    ctx.stroke()
  }

  const endDraw = () => {
    setDrawing(false)
  }

  const clearCanvas = () => {
    const canvas = canvasRef.current
    if (!canvas) return
    const ctx = canvas.getContext("2d")
    ctx.clearRect(0, 0, canvas.width, canvas.height)
    setHasStroke(false)
  }

  const handleApply = () => {
    if (!hasStroke || !canvasRef.current) return
    // Export transparent PNG (600x200 => 3:1 ratio, >= 300x100px)
    const dataUrl = canvasRef.current.toDataURL("image/png")
    onApply(dataUrl, { width: canvasRef.current.width, height: canvasRef.current.height })
  }

  return (
    <div className="space-y-3">
      <div className="rounded-xl border-2 border-dashed border-slate-300 bg-white overflow-hidden">
        <canvas
          ref={canvasRef}
          width={600}
          height={200}
          onMouseDown={startDraw}
          onMouseMove={draw}
          onMouseUp={endDraw}
          onMouseLeave={endDraw}
          onTouchStart={startDraw}
          onTouchMove={draw}
          onTouchEnd={endDraw}
          className="w-full h-44 cursor-crosshair touch-none block"
          aria-label="Vùng vẽ chữ ký"
        />
      </div>
      <div className="flex items-center justify-between gap-2">
        <span className="text-xs text-muted">
          Dùng chuột hoặc màn hình cảm ứng để ký (xuất PNG nền trong suốt 600×200 px).
        </span>
        <div className="flex items-center gap-2">
          <Button type="button" variant="secondary" onClick={clearCanvas} disabled={!hasStroke}>
            <Eraser className="size-4" />
            Xóa
          </Button>
          <Button type="button" variant="primary" onClick={handleApply} disabled={!hasStroke}>
            <Check className="size-4" />
            Dùng chữ ký này
          </Button>
        </div>
      </div>
    </div>
  )
}

import { Eye, EyeOff, KeyRound, LockKeyhole, X } from "lucide-react"
import { useState } from "react"
import { useNavigate } from "react-router-dom"
import toast from "react-hot-toast"
import { authService } from "../../services/auth-service"
import { useAuthStore } from "../../stores/useAuthStore"
import { Button, Input } from "../ui/Primitives"

export default function ChangePasswordModal({ open, onClose, forced = false }) {
  const [oldPassword, setOldPassword] = useState("")
  const [newPassword, setNewPassword] = useState("")
  const [confirmPassword, setConfirmPassword] = useState("")

  const [showOld, setShowOld] = useState(false)
  const [showNew, setShowNew] = useState(false)
  const [showConfirm, setShowConfirm] = useState(false)

  const [fieldErrors, setFieldErrors] = useState({})
  const [serverError, setServerError] = useState("")
  const [submitting, setSubmitting] = useState(false)

  const navigate = useNavigate()
  const logout = useAuthStore((s) => s.logout)

  if (!open) return null

  const hasMinLen = newPassword.length >= 8
  const hasUpper = /[A-Z]/.test(newPassword)
  const hasLower = /[a-z]/.test(newPassword)
  const hasDigit = /\d/.test(newPassword)
  const passedRulesCount = [hasMinLen, hasUpper, hasLower, hasDigit].filter(Boolean).length

  const strengthMeta = !newPassword
    ? null
    : passedRulesCount <= 1
      ? { label: "Yếu", color: "bg-rose-500", text: "text-rose-600", width: "w-1/4" }
      : passedRulesCount === 2
        ? { label: "Trung bình", color: "bg-amber-500", text: "text-amber-600", width: "w-2/4" }
        : passedRulesCount === 3
          ? { label: "Khá", color: "bg-sky-500", text: "text-sky-600", width: "w-3/4" }
          : { label: "Mạnh", color: "bg-emerald-500", text: "text-emerald-600", width: "w-full" }

  const validateForm = () => {
    const errors = {}
    if (!oldPassword || !oldPassword.trim()) {
      errors.oldPassword = "Vui lòng nhập mật khẩu hiện tại"
    }
    if (!newPassword || !newPassword.trim()) {
      errors.newPassword = "Vui lòng nhập mật khẩu mới"
    } else if (!hasMinLen || !hasUpper || !hasLower || !hasDigit) {
      errors.newPassword =
        "Mật khẩu mới phải có tối thiểu 8 ký tự, gồm chữ hoa, chữ thường, số và không trùng mật khẩu cũ."
    } else if (oldPassword && newPassword === oldPassword) {
      errors.newPassword = "Mật khẩu mới không được trùng với mật khẩu hiện tại"
    }
    if (!confirmPassword || !confirmPassword.trim()) {
      errors.confirmPassword = "Vui lòng nhập lại mật khẩu mới"
    } else if (newPassword && confirmPassword !== newPassword) {
      errors.confirmPassword = "Mật khẩu nhập lại không khớp"
    }
    setFieldErrors(errors)
    return Object.keys(errors).length === 0
  }

  const handleSubmit = async (e) => {
    e.preventDefault()
    if (submitting) return
    setServerError("")
    if (!validateForm()) return

    setSubmitting(true)
    try {
      await authService.changePassword(oldPassword, newPassword)
      toast.success("Đổi mật khẩu thành công. Vui lòng đăng nhập lại!")
      logout()
      navigate("/login", { replace: true })
    } catch (err) {
      const errMsg =
        err?.response?.data?.message ||
        err?.message ||
        "Đổi mật khẩu thất bại. Vui lòng kiểm tra lại."
      setServerError(errMsg)
      toast.error(errMsg)
    } finally {
      setSubmitting(false)
    }
  }

  return (
    <div
      className="fixed inset-0 z-50 flex items-center justify-center bg-black/50 p-4"
      onClick={() => {
        if (!forced && onClose) onClose()
      }}
    >
      <div
        className="w-full max-w-[440px] rounded-xl border border-line bg-white p-6 shadow-xl"
        onClick={(e) => e.stopPropagation()}
        role="dialog"
        aria-modal="true"
        aria-labelledby="change-password-title"
      >
        <div className="flex items-start justify-between gap-3 mb-4">
          <div className="flex items-center gap-2.5">
            <span className="flex size-10 items-center justify-center rounded-lg bg-brand-soft text-brand">
              <KeyRound className="size-5" />
            </span>
            <div>
              <h2 id="change-password-title" className="text-lg font-semibold text-ink">
                Đổi mật khẩu
              </h2>
              <p className="text-xs text-muted">
                {forced
                  ? "Đăng nhập lần đầu: bạn bắt buộc phải đổi mật khẩu trước khi tiếp tục."
                  : "Cập nhật mật khẩu bảo mật cho tài khoản của bạn."}
              </p>
            </div>
          </div>
          {!forced && (
            <button
              type="button"
              onClick={onClose}
              aria-label="Đóng"
              className="rounded-lg p-1.5 text-muted hover:bg-canvas hover:text-ink"
            >
              <X className="size-4" />
            </button>
          )}
        </div>

        {serverError && (
          <div className="mb-4 rounded-lg border border-rose-200 bg-rose-50 px-3 py-2 text-xs text-rose-700">
            {serverError}
          </div>
        )}

        <form onSubmit={handleSubmit} className="space-y-4">
          <div>
            <label className="block text-sm font-medium text-ink mb-1">
              Mật khẩu hiện tại <span className="text-brand">*</span>
            </label>
            <div className="relative">
              <Input
                type={showOld ? "text" : "password"}
                value={oldPassword}
                onChange={(e) => setOldPassword(e.target.value)}
                placeholder="Nhập mật khẩu hiện tại"
                className="pr-10"
              />
              <button
                type="button"
                onClick={() => setShowOld((v) => !v)}
                className="absolute right-2.5 top-1/2 -translate-y-1/2 text-muted hover:text-ink"
                aria-label="Hiện/ẩn mật khẩu hiện tại"
              >
                {showOld ? <EyeOff className="size-4" /> : <Eye className="size-4" />}
              </button>
            </div>
            {fieldErrors.oldPassword && (
              <p className="mt-1 text-xs text-rose-600">{fieldErrors.oldPassword}</p>
            )}
          </div>

          <div>
            <label className="block text-sm font-medium text-ink mb-1">
              Mật khẩu mới <span className="text-brand">*</span>
            </label>
            <div className="relative">
              <Input
                type={showNew ? "text" : "password"}
                value={newPassword}
                onChange={(e) => setNewPassword(e.target.value)}
                placeholder="Tối thiểu 8 ký tự (hoa, thường, số)"
                className="pr-10"
              />
              <button
                type="button"
                onClick={() => setShowNew((v) => !v)}
                className="absolute right-2.5 top-1/2 -translate-y-1/2 text-muted hover:text-ink"
                aria-label="Hiện/ẩn mật khẩu mới"
              >
                {showNew ? <EyeOff className="size-4" /> : <Eye className="size-4" />}
              </button>
            </div>
            {strengthMeta && (
              <div className="mt-2">
                <div className="h-1.5 w-full rounded-full bg-slate-100 overflow-hidden">
                  <div className={`h-full transition-all ${strengthMeta.color} ${strengthMeta.width}`} />
                </div>
                <p className={`mt-1 text-xs font-medium ${strengthMeta.text}`}>
                  Độ mạnh: {strengthMeta.label}
                </p>
              </div>
            )}
            {fieldErrors.newPassword && (
              <p className="mt-1 text-xs text-rose-600">{fieldErrors.newPassword}</p>
            )}
          </div>

          <div>
            <label className="block text-sm font-medium text-ink mb-1">
              Nhập lại mật khẩu mới <span className="text-brand">*</span>
            </label>
            <div className="relative">
              <Input
                type={showConfirm ? "text" : "password"}
                value={confirmPassword}
                onChange={(e) => setConfirmPassword(e.target.value)}
                placeholder="Nhập lại mật khẩu mới"
                className="pr-10"
              />
              <button
                type="button"
                onClick={() => setShowConfirm((v) => !v)}
                className="absolute right-2.5 top-1/2 -translate-y-1/2 text-muted hover:text-ink"
                aria-label="Hiện/ẩn xác nhận mật khẩu"
              >
                {showConfirm ? <EyeOff className="size-4" /> : <Eye className="size-4" />}
              </button>
            </div>
            {fieldErrors.confirmPassword && (
              <p className="mt-1 text-xs text-rose-600">{fieldErrors.confirmPassword}</p>
            )}
          </div>

          <div className="flex items-center justify-end gap-2 pt-2">
            {!forced && (
              <Button type="button" variant="secondary" onClick={onClose}>
                Hủy
              </Button>
            )}
            <Button type="submit" variant="primary" loading={submitting}>
              <LockKeyhole className="size-4" />
              Lưu thay đổi
            </Button>
          </div>
        </form>
      </div>
    </div>
  )
}

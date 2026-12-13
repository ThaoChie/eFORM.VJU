import { ArrowRight, CalendarDays, FileCheck2, PenLine, Lock, Ban, AlertTriangle, Clock } from "lucide-react"
import { useNavigate } from "react-router-dom"
import { useEffect, useState } from "react"
import { toast } from "react-hot-toast"
import { M } from "../../common/messages"
import { useAuthStore } from "../../stores/useAuthStore"
import ProgressStepper from "../../components/ui/ProgressStepper"
import StatusTag from "../../components/ui/StatusTag"
import { Button, Card, PageTitle } from "../../components/ui/Primitives"
import { client } from "../../lib/axios/client"
import { notificationService } from "../../services/notification-service"

export default function StudentDashboard() {
  const navigate = useNavigate()
  const user = useAuthStore((state) => state.user)
  const [data, setData] = useState(null)
  const [loading, setLoading] = useState(true)
  const [notifFilter, setNotifFilter] = useState("all") // "all" | "unread"

  useEffect(() => {
    const fetchStudentDashboard = async () => {
      setLoading(true)
      try {
        const res = await client.get("/dashboard/student")
        setData(res)
      } catch (err) {
        toast.error("Lỗi khi tải dữ liệu trang tổng quan")
      } finally {
        setLoading(false)
      }
    }
    fetchStudentDashboard()
  }, [])

  if (loading) {
    return <div className="p-8 text-center text-muted">Đang tải dữ liệu tổng quan sinh viên...</div>
  }

  const isLeader = data?.isLeader ?? ["class-leader", "CLASS_LEADER"].includes(user?.role)
  const pendingLeaderReviews = data?.pendingLeaderReviews || 0
  const hasSignature = data?.hasSignature ?? !!user?.signatureSpecimenUrl

  const semester = data?.semester || null
  const formVersion = data?.formVersion || ""
  const myForm = data?.myForm || null
  const canCompose = data?.canCompose ?? (semester?.periodStatus === "DANG_MO" && !semester?.isExpired && !semester?.isLocked)

  const notifications = data?.notifications || []

  return (
    <>
      <PageTitle
        title={`Xin chào, ${(data?.studentName || user?.fullName || user?.name || "Bạn").split(" ").at(-1)}`}
        description="Theo dõi tiến độ và hoàn thành phiếu điểm rèn luyện của bạn."
      />

      {data?.periodNotice && (
        <div className="mb-4 flex items-center gap-3 rounded-xl border border-amber-200 bg-amber-50/80 p-3.5 text-xs text-amber-900 shadow-xs">
          <AlertTriangle className="size-4 text-amber-600 shrink-0" />
          <div className="flex-1">
            <span className="font-semibold">Thông báo kỳ đánh giá: </span>
            {data.periodNotice}
          </div>
        </div>
      )}

      {isLeader && pendingLeaderReviews > 0 && (
        <div className="mb-4 flex flex-wrap items-center gap-3 rounded-lg border border-brand-line bg-brand-soft p-4">
          <FileCheck2 className="size-5 text-brand" />
          <span className="font-medium text-slate-800">
            Có <strong>{pendingLeaderReviews}</strong> phiếu đang chờ bạn duyệt
          </span>
          <Button
            className="ml-auto"
            onClick={() => navigate("/class-leader/review")}
          >
            Đi duyệt <ArrowRight className="size-4" />
          </Button>
        </div>
      )}

      {!hasSignature && (
        <div className="mb-4 flex flex-wrap items-center gap-3 rounded-lg border border-brand-line bg-brand-soft p-4">
          <PenLine className="size-5 text-brand" />
          <span className="text-slate-800">
            Bạn chưa có chữ ký. Hãy tải ảnh chữ ký trước khi đẩy duyệt phiếu.
          </span>
          <button
            className="ml-auto font-medium text-brand underline"
            onClick={() => navigate("/student/signature")}
          >
            Tải chữ ký
          </button>
        </div>
      )}

      <div className="grid gap-4 lg:grid-cols-[.8fr_1.2fr]">
        {!semester || !semester.name || semester.periodStatus === "CHUA_MO" ? (
          <Card className="flex flex-col justify-center items-center text-center p-6 bg-slate-50 border-line">
            <CalendarDays className="size-10 text-amber-500 mb-2" />
            <h2 className="text-base font-bold text-slate-800">Hiện chưa có kỳ chấm ĐRL nào đang mở</h2>
            <p className="mt-1 text-xs text-muted max-w-sm">
              Nhà trường hoặc Khoa hiện chưa kích hoạt đợt đánh giá rèn luyện cho sinh viên. Vui lòng quay lại sau khi có thông báo chính thức.
            </p>
          </Card>
        ) : semester.periodStatus === "DA_DONG" || semester.isLocked ? (
          <Card className="flex flex-col justify-center items-center text-center p-6 bg-slate-50 border-line">
            <Lock className="size-10 text-slate-400 mb-2" />
            <h2 className="text-base font-bold text-slate-800">Kỳ đánh giá ĐRL đã khóa sổ</h2>
            <p className="mt-1 text-xs text-muted max-w-sm">
              {semester.name} - Năm học {semester.academicYear} đã kết thúc đánh giá. Cổng tự đánh giá đã đóng và kết quả đang được niêm phong.
            </p>
          </Card>
        ) : semester.periodStatus === "VO_HIEU_HOA" ? (
          <Card className="flex flex-col justify-center items-center text-center p-6 bg-rose-50/40 border-rose-200">
            <Ban className="size-10 text-rose-500 mb-2" />
            <h2 className="text-base font-bold text-slate-800">Kỳ đánh giá ĐRL đang tạm dừng</h2>
            <p className="mt-1 text-xs text-rose-700 max-w-sm">
              Kỳ đánh giá {semester.name} hiện đang tạm dừng hoặc bị vô hiệu hóa. Vui lòng theo dõi thông báo từ Nhà trường.
            </p>
          </Card>
        ) : semester.isExpired ? (
          <Card className="flex flex-col justify-center items-center text-center p-6 bg-amber-50/40 border-amber-200">
            <Clock className="size-10 text-amber-500 mb-2" />
            <h2 className="text-base font-bold text-slate-800">Đã hết hạn tự đánh giá</h2>
            <p className="mt-1 text-xs text-amber-800 max-w-sm">
              Thời hạn nộp phiếu của sinh viên đã kết thúc vào ngày {semester.deadline}. Cổng tự đánh giá đã đóng.
            </p>
          </Card>
        ) : (
          <Card>
            <div className="flex items-center gap-2 text-muted">
              <CalendarDays className="size-5" />
              <span className="text-sm font-medium">Kỳ chấm ĐRL hiện tại</span>
            </div>
            <h2 className="mt-4 text-lg font-semibold text-slate-800">{semester.name} - Năm học {semester.academicYear}</h2>
            <p className="mt-2 text-sm text-muted">{formVersion}</p>
            <div className="mt-5 grid grid-cols-2 border-t border-line pt-4">
              <div>
                <span className="text-xs text-muted">Hạn nộp sinh viên</span>
                <p className="mt-1 font-medium text-slate-800">{semester.deadline || "–"}</p>
              </div>
              <div>
                <span className="text-xs text-muted">Thời gian còn lại</span>
                <p className="mt-1 font-semibold text-brand">Còn {semester.remainingDays ?? 0} ngày</p>
              </div>
            </div>
          </Card>
        )}

        <Card>
          <div className="flex items-center justify-between">
            <h2 className="font-semibold text-slate-800">Phiếu của tôi</h2>
            {myForm?.status && <StatusTag status={myForm.status} />}
          </div>
          <div className="my-7">
            <ProgressStepper current={myForm?.currentStep ?? 0} />
          </div>
          {canCompose ? (
            !myForm ? (
              <Button
                variant="primary"
                className="w-full sm:w-auto"
                onClick={() => navigate("/student/compose")}
              >
                Bắt đầu soạn phiếu
                <ArrowRight className="size-4" />
              </Button>
            ) : (
              <Button
                variant={myForm.status === "Soạn thảo" || myForm.status === "Chưa nộp" || myForm.status === "DRAFT" || myForm.status === "REJECTED" || myForm.status === "Đã chuyển trả" ? "primary" : "secondary"}
                className="w-full sm:w-auto"
                onClick={() => navigate(`/student/compose/${myForm.formId || ""}`)}
              >
                {myForm.status === "Soạn thảo" || myForm.status === "Chưa nộp" || myForm.status === "DRAFT" || myForm.status === "REJECTED" || myForm.status === "Đã chuyển trả"
                  ? "Soạn thảo mẫu biểu"
                  : "Xem phiếu rèn luyện"}
                <ArrowRight className="size-4" />
              </Button>
            )
          ) : (
            <div>
              {myForm ? (
                <Button
                  variant="secondary"
                  className="w-full sm:w-auto"
                  onClick={() => navigate(`/student/compose/${myForm.formId || ""}`)}
                >
                  Xem phiếu rèn luyện
                  <ArrowRight className="size-4" />
                </Button>
              ) : (
                <p className="text-xs text-muted italic">Cổng tự đánh giá đang đóng, chưa thể tạo phiếu mới.</p>
              )}
            </div>
          )}
        </Card>
      </div>

      <Card className="mt-4 p-5">
        <div className="mb-3 flex flex-wrap items-center justify-between gap-2 border-b border-line pb-3">
          <div className="flex items-center gap-2">
            <h2 className="font-bold text-slate-800 text-base">Thông báo công việc</h2>
            {notifications.filter((n) => !n.read).length > 0 && (
              <span className="rounded-full bg-brand-soft px-2 py-0.5 text-xs font-semibold text-brand">
                {notifications.filter((n) => !n.read).length} mới
              </span>
            )}
          </div>
          <div className="flex items-center gap-2">
            <div className="flex rounded-lg bg-slate-100 p-0.5 text-xs font-medium">
              <button
                type="button"
                onClick={() => setNotifFilter("all")}
                className={`px-2.5 py-1 rounded-md transition cursor-pointer ${
                  notifFilter === "all" ? "bg-white text-slate-900 shadow-2xs" : "text-slate-600"
                }`}
              >
                Tất cả
              </button>
              <button
                type="button"
                onClick={() => setNotifFilter("unread")}
                className={`px-2.5 py-1 rounded-md transition cursor-pointer ${
                  notifFilter === "unread" ? "bg-white text-slate-900 shadow-2xs" : "text-slate-600"
                }`}
              >
                Chưa đọc
              </button>
            </div>
            <span className="text-xs text-muted font-medium">{notifications.length} thông báo</span>
          </div>
        </div>
        <div className="divide-y divide-slate-100">
          {(notifFilter === "unread" ? notifications.filter((n) => !n.read) : notifications).length === 0 ? (
            <p className="py-6 text-center text-sm text-muted">
              {notifFilter === "unread" ? "Không có thông báo chưa đọc." : "Không có thông báo mới."}
            </p>
          ) : (
            (notifFilter === "unread" ? notifications.filter((n) => !n.read) : notifications).slice(0, 10).map((item) => {
              const title = item.title || item.text || "Thông báo hệ thống"
              const content = item.content || (item.title ? item.text : "")
              const time = item.time ? (item.time.includes("T") ? new Date(item.time).toLocaleDateString("vi-VN", { day: "2-digit", month: "2-digit", year: "numeric", hour: "2-digit", minute: "2-digit" }) : item.time) : "Vừa xong"
              const isUnread = !item.read

              return (
                <div
                  key={item.id}
                  onClick={async () => {
                    if (!item.read && item.id) {
                      try {
                        await notificationService.markAsRead(item.id)
                        setData((prev) =>
                          prev
                            ? {
                                ...prev,
                                notifications: (prev.notifications || []).map((n) =>
                                  n.id === item.id ? { ...n, read: true } : n
                                ),
                              }
                            : prev
                        )
                      } catch {
                        // Do not block navigation if markAsRead fails
                      }
                    }
                    if (item.linkUrl) {
                      navigate(item.linkUrl)
                    }
                  }}
                  className={`flex items-start gap-3 py-3 transition rounded-lg px-2 -mx-2 ${
                    item.linkUrl || !item.read ? "cursor-pointer hover:bg-slate-50" : ""
                  } ${isUnread ? "bg-blue-50/30" : ""}`}
                >
                  <span
                    className={`mt-1.5 size-2 rounded-full shrink-0 ${
                      isUnread ? "bg-brand" : "bg-slate-300"
                    }`}
                  />
                  <div className="flex-1 min-w-0">
                    <p className={`text-sm ${isUnread ? "font-bold text-slate-900" : "font-medium text-slate-700"}`}>
                      {title}
                    </p>
                    {content && content !== title && (
                      <p className="text-xs text-slate-600 mt-0.5 line-clamp-2">
                        {content}
                      </p>
                    )}
                    <span className="text-[11px] text-muted block mt-1">
                      {time}
                    </span>
                  </div>
                  {item.linkUrl && (
                    <span className="text-xs text-brand font-medium shrink-0 flex items-center gap-1 mt-1 hover:underline">
                      Xem <ArrowRight className="size-3" />
                    </span>
                  )}
                </div>
              )
            })
          )}
        </div>
      </Card>
    </>
  )
}

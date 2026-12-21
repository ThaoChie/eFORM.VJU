import { useEffect, useState } from "react"
import { useNavigate } from "react-router-dom"
import { Layers, ArrowRight, RefreshCw, CheckSquare } from "lucide-react"
import toast from "react-hot-toast"
import { ActionViewButton, Button, Card, PageTitle, Pagination, Table } from "../../components/ui/Primitives"
import { batchService } from "../../services/batch-service"
import { useAuthStore } from "../../stores/useAuthStore"
import SignConfirmModal from "../../components/signature/SignConfirmModal"
import BatchSignProgress from "../../components/signature/BatchSignProgress"

export default function BatchListPage() {
  const navigate = useNavigate()
  const currentUser = useAuthStore((s) => s.user)
  const [batches, setBatches] = useState([])
  const [loading, setLoading] = useState(true)
  const [page, setPage] = useState(1)
  const [pageSize, setPageSize] = useState(10)

  // Chọn nhiều lô để ký duyệt hàng loạt
  const [selectedBatchIds, setSelectedBatchIds] = useState([])
  const [signingBatchIds, setSigningBatchIds] = useState([])
  const [signModalOpen, setSignModalOpen] = useState(false)
  const [progressOpen, setProgressOpen] = useState(false)
  const [signProgress, setSignProgress] = useState({ total: 0, done: 0, failed: 0, currentItem: "", logs: [] })

  const fetchBatches = async () => {
    setLoading(true)
    try {
      const data = await batchService.list()
      const valid = (Array.isArray(data) ? data : []).filter(
        (b) => Number(b.pending || 0) > 0 || Number(b.done || 0) > 0
      )
      setBatches(valid)
      setSelectedBatchIds((prev) => prev.filter((id) => valid.some((b) => b.id === id && Number(b.pending || 0) > 0)))
    } catch (err) {
      console.error("Lỗi khi tải danh sách lô lớp:", err)
    } finally {
      setLoading(false)
    }
  }

  useEffect(() => {
    fetchBatches()
  }, [])

  const totalPending = batches.reduce((sum, b) => sum + Number(b.pending || 0), 0)
  const selectableBatches = batches.filter((b) => Number(b.pending || 0) > 0)
  const allSelectableChecked =
    selectableBatches.length > 0 && selectableBatches.every((b) => selectedBatchIds.includes(b.id))

  const selectedPendingFormsCount = batches
    .filter((b) => selectedBatchIds.includes(b.id))
    .reduce((sum, b) => sum + Number(b.pending || 0), 0)

  const toggleSelectBatch = (id) => {
    setSelectedBatchIds((prev) => (prev.includes(id) ? prev.filter((x) => x !== id) : [...prev, id]))
  }

  const toggleSelectAll = () => {
    if (allSelectableChecked) {
      setSelectedBatchIds([])
    } else {
      setSelectedBatchIds(selectableBatches.map((b) => b.id))
    }
  }

  const handleConfirmBatchSign = async (sigImage) => {
    const finalSig = sigImage || currentUser?.signatureSpecimenUrl
    if (!finalSig) {
      toast.error("ERR-015: Bạn chưa thiết lập ảnh chữ ký số Trưởng khoa.")
      return
    }
    setSignModalOpen(false)
    setSigningBatchIds([...selectedBatchIds])
    setProgressOpen(true)

    try {
      // Thu thập tất cả các phiếu CLASS_APPROVED từ các lô đã chọn
      const formItems = []
      for (const classId of selectedBatchIds) {
        const res = await batchService.getBatchForms(classId, "PENDING")
        const list = Array.isArray(res) ? res : res?.data || []
        list.forEach((f) => {
          if (f.status === "CLASS_APPROVED") {
            formItems.push({ ...f, classId })
          }
        })
      }

      if (formItems.length === 0) {
        setProgressOpen(false)
        setSigningBatchIds([])
        toast.error("Không có phiếu nào ở trạng thái Chờ khoa ký trong các lô đã chọn.")
        return
      }

      const formIds = formItems.map((f) => f.id)
      setSignProgress({
        total: formIds.length,
        done: 0,
        failed: 0,
        currentItem: "Đang gửi yêu cầu ký số PAdES cho các lô đã chọn...",
        logs: [],
      })

      const result = await batchService.signBatch(formIds, finalSig)
      const successCount = result?.successCount ?? formIds.length
      const failedCount = result?.failedCount ?? 0
      const errors = Array.isArray(result?.errors) ? result.errors : []

      const logs = formItems.map((item) => {
        const err = errors.find((e) => String(e.formId) === String(item.id))
        return {
          name: `${item.studentName || "Sinh viên"} (${item.studentCode || item.id})`,
          ok: !err,
          error: err?.message,
        }
      })

      setSignProgress({
        total: formIds.length,
        done: successCount,
        failed: failedCount,
        currentItem: failedCount === 0 ? "Hoàn tất ký duyệt lô!" : "Hoàn tất kèm một số lỗi",
        logs,
      })

      if (failedCount === 0) {
        toast.success(`Đã ký số PAdES thành công ${successCount} phiếu!`)
      } else {
        toast.error(`Ký thành công ${successCount} phiếu, lỗi ${failedCount} phiếu.`)
      }
      setSelectedBatchIds([])
      await fetchBatches()
    } catch (err) {
      toast.error(err?.response?.data?.message || err.message || "Lỗi khi ký duyệt lô")
      setSignProgress((prev) => ({
        ...prev,
        failed: prev.total || 1,
        currentItem: err?.response?.data?.message || err.message || "Lỗi xử lý ký duyệt lô",
      }))
    } finally {
      setSigningBatchIds([])
    }
  }

  return (
    <>
      <div className="flex flex-wrap items-center justify-between gap-4">
        <PageTitle
          title="Duyệt phiếu khoa"
          description="Mỗi lô tương ứng với một lớp đã qua duyệt thẩm định cấp lớp và chuyển lên Khoa."
        />
        <div className="flex flex-wrap items-center gap-2">
          <Button variant="secondary" onClick={fetchBatches} disabled={loading}>
            <RefreshCw className={`size-4 mr-1 ${loading ? "animate-spin" : ""}`} />
            Làm mới
          </Button>
          {selectedBatchIds.length > 0 && (
            <Button
              variant="primary"
              onClick={() => setSignModalOpen(true)}
            >
              <CheckSquare className="size-4 mr-1" />
              Ký duyệt lô ({selectedBatchIds.length} lớp • {selectedPendingFormsCount} phiếu)
            </Button>
          )}
          {totalPending > 0 && (
            <Button
              variant="primary"
              className="bg-brand text-white"
              onClick={() => navigate("/dean/batches/all")}
            >
              Xét duyệt toàn bộ ({totalPending} phiếu chờ ký) <ArrowRight className="size-4 ml-1" />
            </Button>
          )}
        </div>
      </div>

      {loading ? (
        <Card className="p-12 text-center text-muted">
          <div className="animate-spin inline-block size-8 border-3 border-brand border-t-transparent rounded-full mb-3" />
          <p className="text-sm">Đang tải danh sách các lô lớp trực thuộc Khoa...</p>
        </Card>
      ) : batches.length === 0 ? (
        <Card className="p-12 text-center text-muted">
          <Layers className="mx-auto size-12 text-slate-300 mb-3" />
          <h3 className="text-base font-semibold text-slate-700">Chưa có lô lớp nào chờ khoa duyệt</h3>
          <p className="text-sm text-slate-500 mt-1">
            Hiện chưa có lớp nào thuộc Khoa có phiếu đã qua cấp lớp hoặc đã ký duyệt.
          </p>
        </Card>
      ) : (
        <div>
          <Table
            rows={batches.slice((page - 1) * pageSize, page * pageSize)}
            columns={[
              {
                key: "select",
                title: (
                  <input
                    type="checkbox"
                    checked={allSelectableChecked}
                    disabled={selectableBatches.length === 0}
                    onChange={toggleSelectAll}
                    aria-label="Chọn tất cả lô chờ ký"
                    className="accent-brand cursor-pointer"
                  />
                ),
                render: (r) => (
                  <input
                    type="checkbox"
                    checked={selectedBatchIds.includes(r.id)}
                    disabled={Number(r.pending || 0) === 0}
                    onChange={() => toggleSelectBatch(r.id)}
                    aria-label={`Chọn lô ${r.className || r.classCode}`}
                    className="accent-brand cursor-pointer disabled:opacity-40"
                  />
                ),
              },
              {
                key: "class",
                title: "Lớp",
                render: (r) => (
                  <div>
                    <span className="font-semibold text-slate-900 text-sm block">
                      {r.className || r.classCode}
                    </span>
                    <span className="text-xs text-slate-400 font-mono">
                      {r.classCode || `Lớp #${r.id}`}
                    </span>
                  </div>
                ),
              },
              {
                key: "cohort",
                title: "Niên khóa",
                render: (r) => (
                  <span className="text-sm text-slate-700">
                    {r.academicCohort || "—"}
                  </span>
                ),
              },
              {
                key: "size",
                title: "Sĩ số",
                render: (r) => (
                  <span className="text-sm text-slate-700">
                    {r.size || 0} SV
                  </span>
                ),
              },
              {
                key: "submitted",
                title: "Chưa qua Lớp duyệt",
                render: (r) => (
                  <span className="text-sm text-slate-500">
                    {r.submitted || 0} phiếu
                  </span>
                ),
              },
              {
                key: "pending",
                title: "Chờ khoa ký",
                render: (r) =>
                  r.pending > 0 ? (
                    <button
                      type="button"
                      onClick={() => navigate(`/dean/batches/${r.id}`)}
                      className="text-sm font-semibold text-rose-600 underline hover:text-rose-800 cursor-pointer"
                      title="Mở chi tiết lô lớp để duyệt"
                    >
                      {r.pending} phiếu
                    </button>
                  ) : (
                    <span className="text-sm text-slate-500">0 phiếu</span>
                  ),
              },
              {
                key: "done",
                title: "Đã hoàn tất",
                render: (r) => (
                  <span
                    className={`text-sm ${
                      r.done > 0 ? "font-semibold text-emerald-600" : "text-slate-500"
                    }`}
                  >
                    {r.done || 0} phiếu
                  </span>
                ),
              },
              {
                key: "reviewer",
                title: "Người duyệt cấp lớp",
                render: (r) => (
                  <span className="text-sm text-slate-700">
                    {r.reviewer || "Cán bộ lớp"}
                  </span>
                ),
              },
              {
                key: "status",
                title: "Trạng thái",
                render: (r) => {
                  const isProcessing = signingBatchIds.includes(r.id)
                  const pendingNum = Number(r.pending || 0)
                  const doneNum = Number(r.done || 0)
                  const status = isProcessing
                    ? "Đang xử lý"
                    : pendingNum > 0 && doneNum > 0
                      ? "Hoàn tất một phần"
                      : pendingNum > 0
                        ? "Chưa ký"
                        : "Hoàn tất"

                  const dotClass = isProcessing
                    ? "bg-blue-500 animate-pulse"
                    : status === "Hoàn tất"
                      ? "bg-emerald-500"
                      : status === "Hoàn tất một phần"
                        ? "bg-amber-500"
                        : "bg-rose-500"

                  const textClass = isProcessing
                    ? "font-medium text-blue-700"
                    : status === "Hoàn tất"
                      ? "font-medium text-emerald-700"
                      : status === "Hoàn tất một phần"
                        ? "font-medium text-amber-700"
                        : "font-medium text-rose-700"

                  return (
                    <div className="flex items-center gap-2 text-sm">
                      <span className={`size-1.5 rounded-full shrink-0 ${dotClass}`} />
                      <span className={textClass}>{status}</span>
                    </div>
                  )
                },
              },
              {
                key: "action",
                title: "Thao tác",
                render: (r) => (
                  <div className="flex items-center gap-1">
                    <ActionViewButton
                      label="Mở xét duyệt lô"
                      onClick={() => navigate(`/dean/batches/${r.id}`)}
                    />
                  </div>
                ),
              },
            ]}
          />

          <Pagination
            currentPage={page}
            pageSize={pageSize}
            totalItems={batches.length}
            onPageChange={setPage}
            onPageSizeChange={setPageSize}
            className="mt-4 rounded-xl border border-line"
          />
        </div>
      )}

      <SignConfirmModal
        open={signModalOpen}
        level={3}
        userName={currentUser?.fullName || "Trưởng khoa"}
        positionLabel="Trưởng Khoa"
        signatureImage={currentUser?.signatureSpecimenUrl}
        summaryData={{
          semesterName: `${selectedBatchIds.length} lớp (${selectedPendingFormsCount} phiếu chờ ký)`,
          totalScore: `${selectedPendingFormsCount} phiếu`,
        }}
        onClose={() => setSignModalOpen(false)}
        onConfirm={handleConfirmBatchSign}
      />

      <BatchSignProgress
        open={progressOpen}
        total={signProgress.total}
        done={signProgress.done}
        failed={signProgress.failed}
        currentItem={signProgress.currentItem}
        logs={signProgress.logs}
        onClose={() => setProgressOpen(false)}
      />
    </>
  )
}

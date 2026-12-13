import { create } from "zustand"
import { reviewService } from "../services/review-service"

export const useReviewStore = create((set) => ({
  items: [],
  processedItems: [],
  loading: false,
  error: null,
  async load(tab = "PENDING") {
    set({ loading: true, error: null })
    try {
      const list = await reviewService.list(0, 100, tab)
      if (tab === "PROCESSED") {
        set({ processedItems: list, loading: false })
      } else {
        set({ items: list, loading: false })
      }
    } catch (err) {
      console.error("Lỗi khi tải danh sách phiếu chờ duyệt:", err)
      set(
        tab === "PROCESSED"
          ? { processedItems: [], loading: false, error: err.message || "Lỗi tải dữ liệu" }
          : { items: [], loading: false, error: err.message || "Lỗi tải dữ liệu" }
      )
    }
  },
  approve: (id) =>
    set((state) => ({
      items: state.items.filter((item) => String(item.id) !== String(id)),
    })),
  removeForm: (id) =>
    set((state) => ({
      items: state.items.filter((item) => String(item.id) !== String(id)),
    })),
}))

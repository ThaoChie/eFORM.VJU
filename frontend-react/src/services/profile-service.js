import { client } from "../lib/axios/client"

export const profileService = {
  async getOptions() {
    return await client.get("/profile/options")
  },
  async completeProfile(payload) {
    return await client.put("/profile/complete", payload)
  },
  async uploadSignature(file) {
    const formData = new FormData()
    formData.append("file", file)
    return await client.post("/profile/signature", formData, {
      headers: { "Content-Type": "multipart/form-data" },
    })
  },
  async uploadCorrectionProof(file) {
    const formData = new FormData()
    formData.append("file", file)
    return await client.post("/profile/correction-requests/proof", formData, {
      headers: { "Content-Type": "multipart/form-data" },
    })
  },
  async submitCorrectionRequest(payload) {
    return await client.post("/profile/correction-requests", payload)
  },
  async getMyCorrectionRequests() {
    return await client.get("/profile/correction-requests/me")
  },
}

import { defineStore } from 'pinia'
import { metaApi } from '@/api'

export const useMetaStore = defineStore('meta', {
  state: () => ({
    channels: [],
    hotTags: [],
    loadingChannels: false,
    loadingTags: false,
  }),
  actions: {
    async fetchChannels(force = false) {
      if (this.channels.length && !force) return this.channels
      this.loadingChannels = true
      try {
        const res = await metaApi.getChannels()
        const list = Array.isArray(res) ? res : res?.items || []
        this.channels = list
        return list
      } finally {
        this.loadingChannels = false
      }
    },
    async fetchHotTags(limit = 15, force = false) {
      if (this.hotTags.length && !force) return this.hotTags
      this.loadingTags = true
      try {
        const res = await metaApi.getHotTags(limit)
        const list = Array.isArray(res) ? res : res?.items || []
        this.hotTags = list
        return list
      } finally {
        this.loadingTags = false
      }
    },
  },
})

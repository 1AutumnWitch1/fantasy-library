<script setup lang="ts">
import LibraryHeader from './components/LibraryHeader.vue'
import { useInboxBadge } from './reader/useInboxBadge'

useInboxBadge()
</script>

<template>
  <LibraryHeader />
  <RouterView />
</template>

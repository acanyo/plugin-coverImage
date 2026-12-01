import { definePlugin } from '@halo-dev/ui-shared'
import { Extension } from '@tiptap/core'
import { markRaw } from 'vue'
import IconImage from '~icons/lucide/image'
import { coverManagePermission } from './api/cover'
import CoverGeneratorToolbarItem from './components/CoverGeneratorToolbarItem.vue'
import FillCoverListAction from './components/FillCoverListAction.vue'
import './assets/cover-ui.css'

const CoverGeneratorExtension = Extension.create({
  name: 'coverGenerator',
  addOptions() {
    return {
      getToolbarItems({ editor }: { editor: any }) {
        return [
          {
            priority: 1000,
            component: markRaw(CoverGeneratorToolbarItem),
            props: {
              editor,
              isActive: false,
              disabled: false,
            },
          },
        ]
      },
    }
  },
})

export default definePlugin({
  components: {},
  routes: [
    {
      parentName: 'Root',
      route: {
        path: '/cover-images',
        name: 'CoverImageManagement',
        component: () => import('./components/CoverManagement.vue'),
        meta: {
          title: '封面管理',
          searchable: true,
          permissions: [coverManagePermission],
          menu: {
            name: '封面管理',
            group: 'content',
            icon: markRaw(IconImage),
            priority: 30,
            mobile: true,
          },
        },
      },
    },
  ],
  extensionPoints: {
    'default:editor:extension:create': () => {
      return [CoverGeneratorExtension] as any[]
    },
    'post:list-item:operation:create': (post) => [
      {
        priority: 35,
        component: markRaw(FillCoverListAction),
        props: { postName: post.value.post.metadata.name },
        permissions: [coverManagePermission],
        hidden: Boolean(post.value.post.spec.cover?.trim()),
      },
    ],
  },
})

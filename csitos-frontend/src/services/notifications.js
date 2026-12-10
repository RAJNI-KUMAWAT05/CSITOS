import toast from 'react-hot-toast'

const notify={
 error:(message,options)=>toast.error(message,options),
 success:(message,options)=>toast.success(message,options),
 warning:(message,options)=>toast(message,{...options,icon:'⚠'}),
 info:(message,options)=>toast(message,{...options,icon:'ℹ'})
}
export default notify

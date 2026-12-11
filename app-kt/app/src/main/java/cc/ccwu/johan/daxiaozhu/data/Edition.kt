package cc.ccwu.johan.daxiaozhu.data

/**
 * 版本标识。达小助本体不再带 productFlavors（外校版有专门的项目），
 * 所以这里直接写死 false：所有 EXT_EDITION 分支在主包里恒不生效，
 * 保留这些分支是为了与外校专门版的代码结构保持一致，方便对照维护。
 */
const val EXT_EDITION: Boolean = false

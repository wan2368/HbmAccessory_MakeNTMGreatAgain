package com.makentmgreatagain.tileentity;

import net.minecraft.tileentity.TileEntity;

/**
 * 输送管道方块实体。
 *
 * <p>只用来承载 TESR 的管段模型，没有任何逻辑与数据。</p>
 */
public class TileEntityRiserPipe extends TileEntity {

	@Override
	public boolean canUpdate() {
		return false;
	}
}

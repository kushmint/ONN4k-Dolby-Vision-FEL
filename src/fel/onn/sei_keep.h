/* SPDX-License-Identifier: GPL-2.0-or-later */
/*
 * Keep every Dolby Vision frame's metadata until the frame is shown.
 *
 * The V4L decoder (amvdec_ports, aml_bind_sei_buffer) has 32 SEI buffers per instance and takes the next
 * one in turn, also when it still belongs to a decoded frame that waits for its display (state "used" is
 * only skipped once one of the buffers was freed). With a deep output pool (vendor.media.c2.vdec.margin 20)
 * and a player that decodes ahead, more than 32 frames can wait: a frame is then shown with the RPU of the
 * frame 32 later, pairs with that frame's EL and composes garbage (green flashes, 2160p60 Syncler).
 *
 * The decoder hands the buffer to the vframe in update_vframe_src_fmt(vf, sei, size, ...), right after the
 * picture is done. There the frame gets a copy from a ring far longer than any pool instead.
 */
#define SEI_KEEP_SLOTS	512
#define SEI_KEEP_SIZE	4096	/* an RPU is under 1 KB; the buffer also holds the other SEI */

static bool sei_keep = true;
module_param(sei_keep, bool, 0644);
MODULE_PARM_DESC(sei_keep, "Give each Dolby Vision frame its own copy of its metadata (default on)");

static u8 *sei_slot[SEI_KEEP_SLOTS];
static atomic_t sei_next = ATOMIC_INIT(0);
static atomic_long_t sei_copied, sei_too_big;
static bool sei_keep_on;

static bool sei_has_rpu(const u8 *p, u32 size)
{
	const u8 *end = p + size;

	while (end - p >= 8) {
		u32 n = get_unaligned_be32(p);

		if (get_unaligned_be32(p + 4) == AUX_DV_SEI)
			return true;
		if (!n || n > end - p - 8)
			return false;
		p += 8 + n;
	}
	return false;
}

static int sei_keep_pre(struct kprobe *p, struct pt_regs *regs)
{
	const u8 *sei = (const u8 *)regs->regs[1];
	u32 size = (u32)regs->regs[2];
	u8 *to;

	if (!READ_ONCE(sei_keep) || !regs->regs[0] || !sei || size < 8 || size > 64 * 1024 ||
	    !sei_has_rpu(sei, size))
		return 0;
	if (size > SEI_KEEP_SIZE) {
		atomic_long_inc(&sei_too_big);
		return 0;
	}
	to = sei_slot[(u32)atomic_inc_return(&sei_next) % SEI_KEEP_SLOTS];
	memcpy(to, sei, size);
	regs->regs[1] = (unsigned long)to;
	atomic_long_inc(&sei_copied);
	return 0;
}

static struct kprobe kp_sei = { .symbol_name = "update_vframe_src_fmt", .pre_handler = sei_keep_pre };

/* Not fatal: without it FEL works as before. */
static void sei_keep_init(void)
{
	int i, ret = -ENOMEM;

	for (i = 0; i < SEI_KEEP_SLOTS; i++) {
		sei_slot[i] = kzalloc(SEI_KEEP_SIZE, GFP_KERNEL);
		if (!sei_slot[i])
			goto fail;
	}
	ret = register_kprobe(&kp_sei);
	if (!ret) {
		sei_keep_on = true;
		return;
	}
fail:
	pr_warn("dvfel: frame metadata copies off (%d)\n", ret);
	while (i--)
		kfree(sei_slot[i]);
}

static void sei_keep_exit(void)
{
	int i;

	if (!sei_keep_on)
		return;
	unregister_kprobe(&kp_sei);
	/* Frames still in the decoders can point into the slots: once used they are left allocated. */
	if (atomic_long_read(&sei_copied))
		return;
	for (i = 0; i < SEI_KEEP_SLOTS; i++)
		kfree(sei_slot[i]);
}

package dev.legionoff.cannons.client;

import dev.legionoff.cannons.CannonType;
import net.minecraft.client.model.EntityModel;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.geom.PartPose;
import net.minecraft.client.model.geom.builders.CubeListBuilder;
import net.minecraft.client.model.geom.builders.LayerDefinition;
import net.minecraft.client.model.geom.builders.MeshDefinition;
import net.minecraft.client.model.geom.builders.PartDefinition;
import net.minecraft.util.Mth;

import java.util.ArrayList;
import java.util.List;

/**
 * Units are pixels (16 = one block), +Y up, +Z forward, origin on the ground; +X is the left side.
 * Every design has a "barrel" part pivoting at the trunnion and wheels "left*" / "right*".
 */
public class CannonModel extends EntityModel<CannonRenderState> {
	// texture areas, see tools/texture.py
	private static final int OAK = 0, DARK_WOOD = 1, IRON = 2, DARK_IRON = 3;

	private final ModelPart barrel;
	private final List<ModelPart> left = new ArrayList<>();
	private final List<ModelPart> right = new ArrayList<>();

	public CannonModel(ModelPart root) {
		super(root);
		barrel = root.getChild("barrel");
		for (int i = 0; i < 2; i++) {
			if (root.hasChild("left" + i)) left.add(root.getChild("left" + i));
			if (root.hasChild("right" + i)) right.add(root.getChild("right" + i));
		}
	}

	@Override
	public void setupAnim(CannonRenderState state) {
		super.setupAnim(state);
		barrel.xRot = -state.elevation * Mth.DEG_TO_RAD;
		for (ModelPart wheel : left) wheel.xRot = state.wheelLeft;
		for (ModelPart wheel : right) wheel.xRot = state.wheelRight;
	}

	private static CubeListBuilder box(CubeListBuilder b, int material, float x, float y, float z, float w, float h, float d) {
		return b.texOffs((material & 1) * 128, (material >> 1) * 128).addBox(x, y, z, w, h, d);
	}

	/** A barrel section centred on the bore axis. */
	private static void tube(CubeListBuilder b, int material, float size, float z, float length) {
		float half = size / 2;
		// two crossed boxes give an eight-sided look
		box(b, material, -half, -half + 1, z, size, size - 2, length);
		box(b, material, -half + 1, -half, z, size - 2, size, length);
	}

	public static LayerDefinition create(CannonType type) {
		MeshDefinition mesh = new MeshDefinition();
		PartDefinition root = mesh.getRoot();
		switch (type) {
			case IRON -> fieldGun(root);
			case CLASSIC -> navalGun(root);
			case MORTAR -> mortar(root);
		}
		return LayerDefinition.create(mesh, 256, 256);
	}

	/** Field gun with two large spoked wheels and a trail. */
	private static void fieldGun(PartDefinition root) {
		CubeListBuilder barrel = CubeListBuilder.create();
		box(barrel, DARK_IRON, -2, -2, -15, 4, 4, 3);      // cascabel knob
		tube(barrel, IRON, 10, -12, 12);                   // breech
		tube(barrel, DARK_IRON, 11, -12, 2);
		tube(barrel, DARK_IRON, 10.5f, -1, 2);
		tube(barrel, IRON, 8, 0, 14);
		tube(barrel, DARK_IRON, 8.6f, 13, 2);
		tube(barrel, IRON, 7, 14, 10);
		tube(barrel, DARK_IRON, 9, 23, 5);                 // muzzle ring
		box(barrel, DARK_IRON, -1.5f, -1.5f, 27.2f, 3, 3, 1); // bore
		box(barrel, DARK_IRON, -7, -1.5f, -1.5f, 14, 3, 3);   // trunnions
		box(barrel, DARK_IRON, -1.5f, 4, -10, 3, 2, 3);       // vent
		root.addOrReplaceChild("barrel", barrel, PartPose.offset(0, 16, 0));

		CubeListBuilder carriage = CubeListBuilder.create();
		for (float x : new float[] {5.5f, -8.5f}) {
			box(carriage, OAK, x, 8, -8, 3, 8, 14);
			box(carriage, OAK, x, 16, -3, 3, 2, 6);
			box(carriage, DARK_IRON, x - 0.25f, 16.5f, -2, 3.5f, 2, 4);
			box(carriage, DARK_IRON, x - 0.25f, 8, 4, 3.5f, 8.2f, 2);
		}
		box(carriage, OAK, -5.5f, 8, -6, 11, 3, 10);
		box(carriage, DARK_IRON, -13, 8.5f, -1.5f, 26, 3, 3); // axle
		root.addOrReplaceChild("carriage", carriage, PartPose.ZERO);

		CubeListBuilder trail = CubeListBuilder.create();
		box(trail, DARK_WOOD, -4, -2.5f, -22, 8, 5, 22);
		box(trail, DARK_IRON, -4.5f, -3, -24, 9, 3, 4);
		root.addOrReplaceChild("trail", trail, PartPose.offsetAndRotation(0, 11, -6, -0.38f, 0, 0));

		spokedWheel(root, "left0", 11.5f, 10, 0, 10);
		spokedWheel(root, "right0", -11.5f, 10, 0, 10);
	}

	private static void spokedWheel(PartDefinition root, String name, float x, float y, float z, float radius) {
		CubeListBuilder hub = CubeListBuilder.create();
		box(hub, DARK_IRON, -2, -2.5f, -2.5f, 4, 5, 5);
		PartDefinition wheel = root.addOrReplaceChild(name, hub, PartPose.offset(x, y, z));
		float segment = 2 * radius * (float) Math.tan(Math.PI / 12) + 0.3f;
		for (int i = 0; i < 12; i++) {
			CubeListBuilder rim = CubeListBuilder.create();
			box(rim, DARK_WOOD, -1.5f, radius - 2.2f, -segment / 2, 3, 2, segment);
			box(rim, DARK_IRON, -1.6f, radius - 0.5f, -segment / 2, 3.2f, 0.6f, segment);
			wheel.addOrReplaceChild("rim" + i, rim, PartPose.rotation(i * (float) Math.PI / 6, 0, 0));
		}
		for (int i = 0; i < 4; i++) {
			CubeListBuilder spoke = CubeListBuilder.create();
			box(spoke, OAK, -0.8f - i * 0.02f, -radius + 1.5f, -0.9f, 1.6f + i * 0.04f, 2 * radius - 3, 1.8f);
			wheel.addOrReplaceChild("spoke" + i, spoke, PartPose.rotation(i * (float) Math.PI / 4, 0, 0));
		}
	}

	/** Small solid truck wheel. */
	private static void truckWheel(PartDefinition root, String name, float x, float y, float z, float radius) {
		PartDefinition wheel = root.addOrReplaceChild(name, CubeListBuilder.create(), PartPose.offset(x, y, z));
		float side = 2 * radius * (float) Math.tan(Math.PI / 8);
		for (int i = 0; i < 4; i++) {
			CubeListBuilder slab = CubeListBuilder.create();
			box(slab, DARK_WOOD, -1.5f - i * 0.02f, -radius, -side / 2, 3 + i * 0.04f, 2 * radius, side);
			wheel.addOrReplaceChild("slab" + i, slab, PartPose.rotation(i * (float) Math.PI / 4, 0, 0));
		}
		CubeListBuilder cap = CubeListBuilder.create();
		box(cap, DARK_IRON, -2.5f, -1.2f, -1.2f, 5, 2.4f, 2.4f);
		wheel.addOrReplaceChild("cap", cap, PartPose.ZERO);
	}

	/**
	 * Ship style truck carriage, as on a real naval gun: the trunnions rest on the tall front end of the
	 * cheeks, which step down towards the rear. Bigger wheels in front, smaller ones at the back.
	 */
	private static void navalGun(PartDefinition root) {
		float pivot = (float) CannonType.CLASSIC.pivotZ * 16; // trunnion, in front of the centre
		CubeListBuilder barrel = CubeListBuilder.create();
		box(barrel, IRON, -1.5f, -1.5f, -15, 3, 3, 3);
		tube(barrel, IRON, 9, -12, 11);
		tube(barrel, DARK_IRON, 10, -12, 2);
		tube(barrel, DARK_IRON, 9.6f, -2, 2);
		tube(barrel, IRON, 7.5f, 0, 14);
		tube(barrel, DARK_IRON, 8, 12, 1.5f);
		tube(barrel, IRON, 6.5f, 13.5f, 11);
		tube(barrel, DARK_IRON, 8.5f, 24, 4);
		box(barrel, DARK_IRON, -1.5f, -1.5f, 27.2f, 3, 3, 1);
		box(barrel, DARK_IRON, -7, -1.5f, -1.5f, 14, 3, 3);
		root.addOrReplaceChild("barrel", barrel, PartPose.offset(0, 12, pivot));

		CubeListBuilder carriage = CubeListBuilder.create();
		for (float x : new float[] {5, -8}) {
			box(carriage, OAK, x, 4, pivot - 21, 3, 2.5f, 26);      // runner along the whole length
			box(carriage, OAK, x, 6.5f, pivot - 4, 3, 6, 9);        // tall front end
			box(carriage, OAK, x, 6.5f, pivot - 8, 3, 4.5f, 4);     // steps down to the rear
			box(carriage, OAK, x, 6.5f, pivot - 12, 3, 3, 4);
			box(carriage, OAK, x, 6.5f, pivot - 16, 3, 1.5f, 4);
			box(carriage, DARK_IRON, x - 0.25f, 11, pivot - 2, 3.5f, 2, 4); // trunnion cap
		}
		box(carriage, OAK, -5, 4.5f, pivot + 2, 10, 3, 3);          // front transom
		box(carriage, OAK, -5, 4, pivot - 20, 10, 2, 4);            // rear bed, the breech swings down before it
		box(carriage, DARK_IRON, -10, 4, pivot - 0.5f, 20, 2, 2);   // front axle
		box(carriage, DARK_IRON, -10, 2.5f, pivot - 18, 20, 2, 2);  // rear axle
		root.addOrReplaceChild("carriage", carriage, PartPose.ZERO);

		truckWheel(root, "left0", 9.5f, 5, pivot + 0.5f, 5);
		truckWheel(root, "left1", 9.5f, 3.5f, pivot - 17, 3.5f);
		truckWheel(root, "right0", -9.5f, 5, pivot + 0.5f, 5);
		truckWheel(root, "right1", -9.5f, 3.5f, pivot - 17, 3.5f);
	}

	/** Short fat barrel on a low bed. */
	private static void mortar(PartDefinition root) {
		CubeListBuilder barrel = CubeListBuilder.create();
		tube(barrel, IRON, 11, -6, 7);
		tube(barrel, IRON, 10, 1, 11);
		tube(barrel, DARK_IRON, 12, -1, 2);
		tube(barrel, DARK_IRON, 12, 10, 4);
		box(barrel, DARK_IRON, -3, -3, 13.2f, 6, 6, 1);
		box(barrel, DARK_IRON, -8, -1.5f, -1.5f, 16, 3, 3);
		root.addOrReplaceChild("barrel", barrel, PartPose.offset(0, 11, 0));

		CubeListBuilder bed = CubeListBuilder.create();
		box(bed, DARK_WOOD, -9, 3, -10, 18, 3, 20);
		for (float x : new float[] {6, -9}) {
			box(bed, OAK, x, 6, -6, 3, 5, 12);
			box(bed, DARK_IRON, x - 0.25f, 10, -2, 3.5f, 3, 4);
		}
		box(bed, OAK, -6, 6, 4, 12, 3, 3);
		root.addOrReplaceChild("carriage", bed, PartPose.ZERO);

		truckWheel(root, "left0", 10.5f, 3.5f, 6, 3.5f);
		truckWheel(root, "left1", 10.5f, 3.5f, -6, 3.5f);
		truckWheel(root, "right0", -10.5f, 3.5f, 6, 3.5f);
		truckWheel(root, "right1", -10.5f, 3.5f, -6, 3.5f);
	}
}

import SwiftUI

// MARK: - Top Bar & Controls Bar (Owner, Filter, Templates, Share, QR, Orientation, Hide Empty)

internal struct TimetableTopBarView: View {
    let timetable: WeeklyTimetable
    let activeFriend: FriendSchedule?
    let resolvedAccent: CampusAccentColor
    let highContrast: Bool
    let minTouch: CGFloat
    let onClose: () -> Void

    @Environment(\.colorScheme) private var colorScheme

    var body: some View {
        HStack(alignment: .center, spacing: 12) {
            VStack(alignment: .leading, spacing: 3) {
                Text("SEMESTRE \(timetable.semester)")
                    .font(CampusTheme.tabularFont(size: 11, weight: .bold))
                    .tracking(0.9)
                    .foregroundStyle(CampusTheme.mutedText(for: colorScheme, highContrast: highContrast))

                Text(activeFriend == nil ? "Grade Horária" : "Grade de \(activeFriend?.friendName ?? "")")
                    .font(CampusTheme.font(size: 26, weight: .bold))
                    .foregroundStyle(CampusTheme.primaryText(for: colorScheme, highContrast: highContrast))
                    .lineLimit(1)
                    .minimumScaleFactor(0.8)
            }

            Spacer()

            Button {
                onClose()
            } label: {
                Image(systemName: "xmark")
                    .font(CampusTheme.iconFont(size: 14, weight: .bold))
                    .foregroundStyle(CampusTheme.secondaryText(for: colorScheme, highContrast: highContrast))
                    .frame(width: 40, height: 40)
                    .liquidGlassCapsule(selected: false, accent: resolvedAccent.primary(for: colorScheme), highContrast: highContrast)
            }
            .buttonStyle(.plain)
            .minimumTouchTarget(minTouch)
            .accessibilityLabel("Fechar grade")
        }
    }
}

internal struct TimetableControlsBarView: View {
    @Bindable var store: CampusStore
    let timetable: WeeklyTimetable
    let activeFriend: FriendSchedule?
    let resolvedAccent: CampusAccentColor
    let highContrast: Bool
    let minTouch: CGFloat
    @Binding var selectedFilter: String
    @Binding var hideEmptyHours: Bool
    @Binding var isReducedMode: Bool
    let myBundleJson: String
    let mySuggestedFilename: String
    let myShareTitle: String
    let onSelectTemplate: (UfopCurriculumTemplate) -> Void
    let onShowFileImporter: () -> Void
    let onOpenQr: (GradeQrMode) -> Void

    @Environment(\.colorScheme) private var colorScheme

    private var isHorizontalOrientation: Bool { store.timetableOrientation == "horizontal" }

    var body: some View {
        let primary = resolvedAccent.primary(for: colorScheme)
        let onPrimary = resolvedAccent.onPrimary(for: colorScheme)
        let templates = store.listUfopTemplates()
        let controlSize: CGFloat = minTouch >= 56 ? 52 : 40

        VStack(alignment: .leading, spacing: 10) {
            // Linha 1: Seletor de grade com truncation + Semestre/Filtro fixo + Compartilhar circular icon-only
            HStack(spacing: 8) {
                ownerPickerMenu(primary: primary, activeFriend: activeFriend, templates: templates)
                    .layoutPriority(0)

                if activeFriend == nil {
                    Menu {
                        ForEach(timetable.availableFilters, id: \.self) { filter in
                            Button {
                                selectedFilter = filter
                            } label: {
                                if selectedFilter == filter {
                                    Label(filter, systemImage: "checkmark")
                                } else {
                                    Text(filter)
                                }
                            }
                        }
                    } label: {
                        HStack(spacing: 4) {
                            Text(selectedFilter == "Todas" ? timetable.semester : selectedFilter)
                                .font(CampusTheme.tabularFont(size: 12, weight: .semibold))
                                .lineLimit(1)
                            Image(systemName: "chevron.down")
                                .font(CampusTheme.iconFont(size: 10, weight: .bold))
                        }
                        .foregroundStyle(CampusTheme.accessibleTextColor(primary, scheme: colorScheme, accent: resolvedAccent))
                        .padding(.horizontal, 11)
                        .frame(minHeight: controlSize)
                        .liquidGlassCapsule(selected: false, accent: primary, interactive: true, highContrast: highContrast)
                    }
                    .fixedSize(horizontal: true, vertical: false)
                    .layoutPriority(1)
                    .minimumTouchTarget(minTouch)
                    .accessibilityLabel("Semestre e filtro: \(selectedFilter == "Todas" ? timetable.semester : selectedFilter)")
                } else {
                    Text(timetable.semester)
                        .font(CampusTheme.tabularFont(size: 12, weight: .bold))
                        .foregroundStyle(CampusTheme.secondaryText(for: colorScheme, highContrast: highContrast))
                        .padding(.horizontal, 11)
                        .frame(minHeight: controlSize)
                        .liquidGlassCapsule(selected: false, accent: primary, interactive: false, highContrast: highContrast)
                        .fixedSize(horizontal: true, vertical: false)
                        .layoutPriority(1)
                }

                Spacer(minLength: 4)

                ShareLink(
                    item: UfopGradeTransferable(
                        jsonPayload: myBundleJson,
                        suggestedFilename: mySuggestedFilename,
                        displayTitle: myShareTitle
                    ),
                    preview: SharePreview(
                        mySuggestedFilename,
                        icon: Image(systemName: "calendar.badge.plus")
                    )
                ) {
                    Image(systemName: "square.and.arrow.up")
                        .font(CampusTheme.iconFont(size: 15, weight: .bold))
                        .foregroundStyle(resolvedAccent.textOnHighlightSurface(for: colorScheme))
                        .frame(width: controlSize, height: controlSize)
                        .background(Circle().fill(resolvedAccent.surface2(for: colorScheme)))
                        .overlay {
                            if highContrast {
                                Circle()
                                    .strokeBorder(CampusTheme.cardBorder(for: colorScheme, highContrast: true), lineWidth: 1.5)
                            }
                        }
                }
                .buttonStyle(.plain)
                .fixedSize(horizontal: true, vertical: false)
                .layoutPriority(2)
                .minimumTouchTarget(minTouch)
                .accessibilityLabel("Compartilhar minha grade em arquivo .ufopgrade")
            }

            // Linha 2: Orientação (icon-only), Densidade (icon-only), Faixa horária (texto curto) + QR (icon-only)
            HStack(spacing: 8) {
                Button {
                    withAnimation(.spring(response: 0.25, dampingFraction: 0.85)) {
                        store.timetableOrientation = isHorizontalOrientation ? "vertical" : "horizontal"
                    }
                } label: {
                    Image(systemName: isHorizontalOrientation ? "rectangle.split.1x2" : "rectangle.split.3x1")
                        .font(CampusTheme.iconFont(size: 15, weight: .bold))
                        .foregroundStyle(isHorizontalOrientation ? onPrimary : CampusTheme.secondaryText(for: colorScheme, highContrast: highContrast))
                        .frame(width: controlSize, height: controlSize)
                        .background(
                            Circle().fill(
                                isHorizontalOrientation
                                    ? primary
                                    : CampusTheme.secondarySurface(for: colorScheme, highContrast: highContrast, accent: resolvedAccent)
                            )
                        )
                        .overlay {
                            if highContrast {
                                Circle().strokeBorder(CampusTheme.cardBorder(for: colorScheme, highContrast: true), lineWidth: 1.5)
                            }
                        }
                }
                .buttonStyle(.plain)
                .minimumTouchTarget(minTouch)
                .accessibilityLabel(isHorizontalOrientation ? "Orientação horizontal ativa. Toque para vertical" : "Orientação vertical ativa. Toque para horizontal")

                Button {
                    withAnimation(.spring(response: 0.25, dampingFraction: 0.85)) {
                        isReducedMode.toggle()
                    }
                } label: {
                    Image(systemName: isReducedMode ? "arrow.up.left.and.arrow.down.right" : "arrow.down.right.and.arrow.up.left")
                        .font(CampusTheme.iconFont(size: 14, weight: .bold))
                        .foregroundStyle(isReducedMode ? onPrimary : CampusTheme.secondaryText(for: colorScheme, highContrast: highContrast))
                        .frame(width: controlSize, height: controlSize)
                        .background(
                            Circle().fill(
                                isReducedMode
                                    ? primary
                                    : CampusTheme.secondarySurface(for: colorScheme, highContrast: highContrast, accent: resolvedAccent)
                            )
                        )
                        .overlay {
                            if highContrast {
                                Circle().strokeBorder(CampusTheme.cardBorder(for: colorScheme, highContrast: true), lineWidth: 1.5)
                            }
                        }
                }
                .buttonStyle(.plain)
                .minimumTouchTarget(minTouch)
                .accessibilityLabel(isReducedMode ? "Densidade compacta ativa. Toque para normal" : "Densidade normal ativa. Toque para compacta")

                Button {
                    withAnimation(.snappy) {
                        hideEmptyHours.toggle()
                    }
                } label: {
                    HStack(spacing: 6) {
                        Image(systemName: "clock")
                            .font(CampusTheme.iconFont(size: 13, weight: .semibold))
                        Text(hideEmptyHours ? "Meus horários" : "07:30–22:40")
                            .font(CampusTheme.tabularFont(size: 12, weight: .semibold))
                            .lineLimit(1)
                    }
                    .foregroundStyle(!hideEmptyHours ? onPrimary : CampusTheme.primaryText(for: colorScheme, highContrast: highContrast))
                    .padding(.horizontal, 12)
                    .frame(minHeight: controlSize)
                    .liquidGlassCapsule(selected: !hideEmptyHours, accent: primary, interactive: true, highContrast: highContrast)
                }
                .buttonStyle(.plain)
                .minimumTouchTarget(minTouch)
                .accessibilityLabel(hideEmptyHours ? "Exibindo meus horários. Toque para grade completa de 07:30 às 22:40" : "Exibindo grade completa de 07:30 às 22:40. Toque para só meus horários")

                Spacer(minLength: 4)

                Button {
                    onOpenQr(activeFriend == nil ? .myQr : .scanQr)
                } label: {
                    Image(systemName: "qrcode")
                        .font(CampusTheme.iconFont(size: 15, weight: .bold))
                        .foregroundStyle(CampusTheme.secondaryText(for: colorScheme, highContrast: highContrast))
                        .frame(width: controlSize, height: controlSize)
                        .background(
                            Circle().fill(
                                CampusTheme.secondarySurface(for: colorScheme, highContrast: highContrast, accent: resolvedAccent)
                            )
                        )
                        .overlay {
                            if highContrast {
                                Circle().strokeBorder(CampusTheme.cardBorder(for: colorScheme, highContrast: true), lineWidth: 1.5)
                            }
                        }
                }
                .buttonStyle(.plain)
                .minimumTouchTarget(minTouch)
                .accessibilityLabel("Abrir QR Code da grade")
            }
        }
    }

    private func ownerPickerMenu(primary: Color, activeFriend: FriendSchedule?, templates: [UfopCurriculumTemplate]) -> some View {
        Menu {
            Button {
                store.selectedFriendScheduleId = nil
            } label: {
                if activeFriend == nil {
                    Label("Minha grade", systemImage: "checkmark")
                } else {
                    Label("Minha grade", systemImage: "person.fill")
                }
            }

            if !store.friendSchedules.isEmpty {
                Section("Grades de amigos") {
                    ForEach(store.friendSchedules) { friend in
                        Button {
                            store.selectedFriendScheduleId = friend.id
                        } label: {
                            if friend.id == activeFriend?.id {
                                Label("\(friend.friendName) (\(friend.semester))", systemImage: "checkmark")
                            } else {
                                Label("\(friend.friendName) (\(friend.semester))", systemImage: "person.crop.circle")
                            }
                        }
                    }
                }
            }

            if activeFriend == nil && !templates.isEmpty {
                Menu("Modelos prontos UFOP") {
                    ForEach(templates) { tpl in
                        Button {
                            onSelectTemplate(tpl)
                        } label: {
                            Text("\(tpl.code) · \(tpl.name)")
                        }
                    }
                }
            }

            Divider()

            Button {
                onShowFileImporter()
            } label: {
                Label("Importar arquivo (.ufopgrade)", systemImage: "doc.badge.plus")
            }

            Button {
                onOpenQr(.scanQr)
            } label: {
                Label("Ler QR Code", systemImage: "qrcode.viewfinder")
            }
        } label: {
            HStack(spacing: 6) {
                if let activeFriend {
                    FriendAvatarCircleView(
                        name: activeFriend.friendName,
                        avatarBase64: activeFriend.avatarBase64,
                        size: 20,
                        accent: primary,
                        onAccent: resolvedAccent.onPrimary(for: colorScheme)
                    )
                    Text(activeFriend.friendName)
                        .font(CampusTheme.font(size: 12, weight: .bold))
                        .lineLimit(1)
                        .truncationMode(.tail)
                } else {
                    Image(systemName: "person.crop.circle.fill")
                        .font(CampusTheme.iconFont(size: 13, weight: .semibold))
                    Text("Minha grade")
                        .font(CampusTheme.font(size: 12, weight: .bold))
                        .lineLimit(1)
                        .truncationMode(.tail)
                }
                Image(systemName: "chevron.down")
                    .font(CampusTheme.iconFont(size: 10, weight: .bold))
            }
            .foregroundStyle(
                activeFriend == nil
                    ? CampusTheme.accessibleTextColor(primary, scheme: colorScheme, accent: resolvedAccent)
                    : resolvedAccent.onPrimary(for: colorScheme)
            )
            .padding(.horizontal, 12)
            .frame(minHeight: minTouch >= 56 ? 52 : 40)
            .liquidGlassCapsule(selected: activeFriend != nil, accent: primary, interactive: true, highContrast: highContrast)
        }
        .minimumTouchTarget(minTouch)
        .accessibilityLabel("Selecionar grade exibida")
    }
}

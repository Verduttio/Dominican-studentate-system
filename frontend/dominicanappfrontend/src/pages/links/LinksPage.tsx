import React, {useEffect, useState} from 'react';
import {Link, useNavigate} from "react-router-dom";
import {DocumentLink, WishesMenuStateDTO} from "../../models/Interfaces";
import useHttp from "../../services/UseHttp";
import {backendUrl} from "../../utils/constants";
import LoadingSpinner from "../../components/LoadingScreen";
import AlertBox from "../../components/AlertBox";
import useIsAdmin from "../../services/UseIsAdmin";
import useIsFunkcyjny from "../../services/UseIsFunkcyjny";


const LinksPage: React.FC = () => {
    const [documentLinks, setDocumentLinks] = useState<DocumentLink[]>([]);
    const { request: getDocumentLinks, error: errorGetDocumentLinks, loading: loadingGetDocumentLinks } = useHttp(`${backendUrl}/api/document-links`, 'GET');
    const {isAdmin, isAdminLoading} = useIsAdmin();
    const {isFunkcyjny, isFunkcyjnyLoading} = useIsFunkcyjny();
    const [wishesVisible, setWishesVisible] = useState(false);

    const { request: wishesMenuStateRequest } = useHttp(
            `${backendUrl}/api/wishes/menu-state`,
            'GET'
        );

    useEffect(() => {
        wishesMenuStateRequest(null, (data: WishesMenuStateDTO) => {
            setWishesVisible(data.visible);
        });
    }, [wishesMenuStateRequest]);

    useEffect(() => {
        getDocumentLinks(null, (data: DocumentLink[]) => {
            setDocumentLinks(data);
        });
    }, [getDocumentLinks]);

    const navigate = useNavigate();

    if (loadingGetDocumentLinks || isAdminLoading || isFunkcyjnyLoading) return <LoadingSpinner/>;
    if (errorGetDocumentLinks) return <AlertBox text={errorGetDocumentLinks} type={"danger"} width={"500px"}/>;

    return (
        <div className="container mt-4 fade-in mb-4">
            <h2 className="entity-header-dynamic-size mb-0">Linki</h2>

            <div className="d-flex justify-content-center">
                {(isFunkcyjny || isAdmin) &&
                    <button
                        className="btn btn-secondary mt-2"
                        onClick={() => navigate("/links/settings")}
                    >
                        Ustawienia
                    </button>
                }
            </div>

            <div className="row g-4 mt-2">
                {/* SALKA */}
                <div className="col-12 col-md-6 d-flex">
                    <Link
                        to="/salka"
                        className="card text-center p-4 shadow-sm hover-effect h-100 w-100 text-decoration-none"
                        style={{
                            cursor: 'pointer',
                            backgroundColor: '#d0e3d4',
                            borderColor: '#d0e3d4'
                        }}
                    >
                        <div className="card-body d-flex align-items-center justify-content-center">
                            <h4 className="card-title text-dark mb-0">
                                Salka
                            </h4>
                        </div>
                    </Link>
                </div>

                {/* ŻYCZENIA */}
                {wishesVisible && (
                    <div className="col-12 col-md-6 d-flex">
                        <Link
                            to="/wishes"
                            className="card text-center p-4 shadow-sm hover-effect h-100 w-100 text-decoration-none"
                            style={{
                                cursor: 'pointer',
                                backgroundColor: '#dfd8ef',
                                borderColor: '#dfd8ef'
                            }}
                        >
                            <div className="card-body d-flex align-items-center justify-content-center">
                                <h4 className="card-title text-dark mb-0">
                                    Życzenia
                                </h4>
                            </div>
                        </Link>
                    </div>
                )}
                {documentLinks.map((doc) => (
                    <div key={doc.id} className="col-12 col-md-6 d-flex">
                        {doc.preview ? (
                            <div className="card shadow-sm hover-effect w-100 h-100">
                                <div className="card-body p-3">
                                    <h4 className="card-title text-dark text-center mb-3">
                                        {doc.title}
                                    </h4>

                                    <iframe
                                        src={doc.url}
                                        title={doc.title}
                                        style={{
                                            width: '100%',
                                            height: '600px',
                                            border: 'none'
                                        }}
                                    />
                                </div>
                            </div>
                        ) : (
                            <a
                                href={doc.url}
                                target="_blank"
                                rel="noopener noreferrer"
                                className="card text-center p-4 shadow-sm hover-effect h-100 w-100 text-decoration-none"
                                style={{ cursor: 'pointer' }}
                            >
                                <div className="card-body d-flex align-items-center justify-content-center">
                                    <h4 className="card-title text-dark mb-0">
                                        {doc.title}
                                    </h4>
                                </div>
                            </a>
                        )}
                    </div>
                ))}
            </div>
        </div>
    );
};

export default LinksPage;
